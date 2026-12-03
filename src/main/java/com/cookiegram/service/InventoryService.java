package com.cookiegram.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cookiegram.model.InventoryItem;
import com.cookiegram.repository.InventoryRepository;
import com.cookiegram.repository.ProductIngredientRepository;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.cookiegram.model.InventoryTransaction;
import com.cookiegram.repository.InventoryTransactionRepository;
import com.cookiegram.repository.OrderInventoryReservationRepository;

/**
 * Provides business logic for Cookiegram inventory management.
 *
 * Supports inventory creation, modification, restocking, stock adjustments,
 * removal, and stock alerts.
 *
 */
@Service
public class InventoryService {

	private final InventoryRepository inventoryRepository;
	private final ProductIngredientRepository ingredientRepository;
	private final InventoryTransactionRepository transactionRepository;
	private final OrderInventoryReservationRepository reservationRepository;

	private static final Set<String> VALID_UNITS = Set.of("kg", "g", "L", "mL", "pieces");

	/**
	 * Constructs the inventory service.
	 *
	 * @param inventoryRepository repository for inventory records
	 * @param ingredientRepository repository for product dependencies
	 * @param transactionRepository repository for inventory history
	 * @param reservationRepository repository for order reservations
	 */
	public InventoryService(
	        InventoryRepository inventoryRepository,
	        ProductIngredientRepository ingredientRepository,
	        InventoryTransactionRepository transactionRepository,
	        OrderInventoryReservationRepository reservationRepository) {

	    this.inventoryRepository = inventoryRepository;
	    this.ingredientRepository = ingredientRepository;
	    this.transactionRepository = transactionRepository;
	    this.reservationRepository = reservationRepository;
	}

	/**
	 * Retrieves all non-archived inventory items.
	 *
	 * @return list of active inventory items
	 */
	public List<InventoryItem> getAllItems() {
		return inventoryRepository.findByArchivedFalse();
	}

	/**
	 * Retrieves an inventory item by its identifier.
	 *
	 * @param id the inventory item identifier
	 * @return the requested inventory item
	 * @throws IllegalArgumentException if the item is not found
	 */
	public InventoryItem getItemById(Long id) {

		return inventoryRepository.findByIdAndArchivedFalse(id)
				.orElseThrow(() -> new IllegalArgumentException("Inventory item not found."));
	}

	/**
	 * Creates a new inventory item.
	 *
	 * @param item the inventory information
	 * @return the saved inventory item
	 * @throws IllegalArgumentException if information is invalid or the item
	 *                                  already exists
	 */
	@Transactional
	public InventoryItem addItem(InventoryItem item) {

		validateItem(item);

		if (inventoryRepository.findByNameIgnoreCaseAndArchivedFalse(item.getName()).isPresent()) {

			throw new IllegalArgumentException("An inventory item with this name already exists.");
		}

		item.setId(null);
		item.setArchived(false);

		item.setVersion(null);

		InventoryItem saved = inventoryRepository.save(item);

		recordTransaction(saved, "INITIAL_STOCK", BigDecimal.ZERO, saved.getQuantity(), "Initial inventory stock");

		return saved;
	}

	/**
	 * Updates an existing inventory item.
	 *
	 * @param id          the inventory item identifier
	 * @param updatedItem the updated inventory information
	 * @return the updated inventory item
	 * @throws IllegalArgumentException if information is invalid
	 */
	@Transactional
	public InventoryItem updateItem(Long id, InventoryItem updatedItem) {

		InventoryItem existing = inventoryRepository
		        .findByIdForUpdate(id)
		        .filter(i -> !i.isArchived())
		        .orElseThrow(() -> new IllegalArgumentException(
		                "Inventory item not found."));

		validateItem(updatedItem);
		
		// Protect measurement units for reserved inventory.
		if (!existing.getUnit().equals(updatedItem.getUnit())) {
		    validateNoActiveReservations(id);
		}
		
		// Protect measurement units used by active products.
		if (!existing.getUnit().equals(updatedItem.getUnit())
				&& ingredientRepository.existsByInventoryItemIdAndProductArchivedFalse(id)) {

			throw new IllegalArgumentException(
					"Cannot change the measurement unit because " + "this item is required by an active product.");
		}

		boolean duplicate = getAllItems().stream()
				.anyMatch(item -> !item.getId().equals(id) && item.getName().equalsIgnoreCase(updatedItem.getName()));

		if (duplicate) {
			throw new IllegalArgumentException("An inventory item with this name already exists.");
		}

		BigDecimal previousQuantity = existing.getQuantity();
		String previousUnit = existing.getUnit();

		existing.setName(updatedItem.getName());
		existing.setCategory(updatedItem.getCategory());
		existing.setUnit(updatedItem.getUnit());
		existing.setQuantity(updatedItem.getQuantity());
		existing.setLowStockThreshold(updatedItem.getLowStockThreshold());
		existing.setAvailable(updatedItem.isAvailable());

		InventoryItem saved = inventoryRepository.save(existing);

		if (!previousUnit.equals(saved.getUnit())) {

			recordTransaction(saved, "UNIT_CHANGE", saved.getQuantity(), saved.getQuantity(),
					"Measurement unit changed from " + previousUnit + " to " + saved.getUnit() + "; previous quantity: "
							+ previousQuantity);

		} else if (previousQuantity.compareTo(saved.getQuantity()) != 0) {

			recordTransaction(saved, "UPDATE", previousQuantity, saved.getQuantity(), "Inventory quantity updated");
		}

		return saved;
	}

	/**
	 * Adds stock to an inventory item and records the change.
	 *
	 * @param id the inventory item identifier
	 * @param additionalQuantity the quantity being added
	 * @return the updated inventory item
	 * @throws IllegalArgumentException if the quantity is invalid
	 */
	@Transactional
	public InventoryItem restockItem(Long id, BigDecimal additionalQuantity) {

		InventoryItem item = getItemById(id);

		validateQuantity(additionalQuantity);

		if (additionalQuantity.compareTo(BigDecimal.ZERO) <= 0) {

			throw new IllegalArgumentException("Restock quantity must be greater than zero.");
		}

		BigDecimal previousQuantity = item.getQuantity();

		BigDecimal updatedQuantity = previousQuantity.add(additionalQuantity);

		validateQuantity(updatedQuantity);

		item.setQuantity(updatedQuantity);

		InventoryItem saved = inventoryRepository.save(item);

		recordTransaction(saved, "RESTOCK", previousQuantity, updatedQuantity, "Additional stock received");

		return saved;
	}

	/**
	 * Adjusts inventory stock and records the change.
	 *
	 * @param id the inventory item identifier
	 * @param adjustment the positive or negative adjustment
	 * @return the updated inventory item
	 * @throws IllegalArgumentException if the adjustment is invalid or results in negative stock
	 */
	@Transactional
	public InventoryItem adjustStock(Long id, BigDecimal adjustment) {

		InventoryItem item = getItemById(id);

		if (adjustment == null || adjustment.compareTo(BigDecimal.ZERO) == 0) {

			throw new IllegalArgumentException("A non-zero adjustment is required.");
		}

		BigDecimal previousQuantity = item.getQuantity();

		BigDecimal updatedQuantity = previousQuantity.add(adjustment);

		validateQuantity(updatedQuantity);

		item.setQuantity(updatedQuantity);

		InventoryItem saved = inventoryRepository.save(item);

		recordTransaction(saved, "ADJUSTMENT", previousQuantity, updatedQuantity, "Manual inventory stock adjustment");

		return saved;
	}


	/**
	 * Archives an inventory item while protecting active
	 * product dependencies and outstanding order reservations.
	 *
	 * @param id the inventory item identifier
	 * @throws IllegalArgumentException if the item is not found,
	 *         required by an active product, or reserved for an order
	 */
	@Transactional
	public void removeItem(Long id) {
	
	    InventoryItem item = inventoryRepository
	            .findByIdForUpdate(id)
	            .filter(i -> !i.isArchived())
	            .orElseThrow(() -> new IllegalArgumentException(
	                    "Inventory item not found."));
	
	    validateNoActiveReservations(id);
	
	    if (ingredientRepository
	            .existsByInventoryItemIdAndProductArchivedFalse(id)) {
	
	        throw new IllegalArgumentException(
	                "Cannot remove this inventory item because "
	                + "it is required by an active product.");
	    }
	
	    item.setArchived(true);
	    item.setAvailable(false);
	
	    inventoryRepository.save(item);
	}


	/**
	 * Retrieves all inventory items requiring stock attention.
	 *
	 * @return low-stock and out-of-stock inventory items
	 */
	public List<InventoryItem> getStockAlerts() {

		return getAllItems().stream().filter(item -> !"IN_STOCK".equals(item.getStockStatus())).toList();
	}

	/**
	 * Calculates inventory summary information.
	 *
	 * @return total, in-stock, low-stock, out-of-stock, and manually unavailable
	 *         item counts
	 */
	public Map<String, Long> getInventorySummary() {

		List<InventoryItem> items = getAllItems();

		long inStock = items.stream().filter(item -> "IN_STOCK".equals(item.getStockStatus())).count();

		long lowStock = items.stream().filter(item -> "LOW_STOCK".equals(item.getStockStatus())).count();

		long outOfStock = items.stream().filter(item -> "OUT_OF_STOCK".equals(item.getStockStatus())).count();

		long unavailable = items.stream().filter(item -> !item.isAvailable()).count();

		return Map.of("totalItems", (long) items.size(), "inStock", inStock, "lowStock", lowStock, "outOfStock",
				outOfStock, "unavailable", unavailable);
	}

	/**
	 * Validates required inventory information.
	 *
	 * @param item the inventory item to validate
	 * @throws IllegalArgumentException if information is invalid
	 */
	private void validateItem(InventoryItem item) {

		if (item.getName() == null || item.getName().isBlank()) {

			throw new IllegalArgumentException("Inventory item name is required.");
		}

		if (item.getCategory() == null || item.getCategory().isBlank()) {

			throw new IllegalArgumentException("Inventory category is required.");
		}

		if (item.getUnit() == null || !VALID_UNITS.contains(item.getUnit().trim())) {

			throw new IllegalArgumentException("Invalid measurement unit.");
		}

		validateQuantity(item.getQuantity());
		validateQuantity(item.getLowStockThreshold());

		item.setName(item.getName().trim());
		item.setCategory(item.getCategory().trim());
		item.setUnit(item.getUnit().trim());

		if (item.getName().length() > 255 || item.getCategory().length() > 255) {

			throw new IllegalArgumentException("Inventory information exceeds the allowed length.");
		}
	}

	/**
	 * Validates an inventory quantity.
	 *
	 * @param quantity the quantity to validate
	 * @throws IllegalArgumentException if quantity is invalid, negative, or outside
	 *                                  supported precision
	 */
	private void validateQuantity(BigDecimal quantity) {

		if (quantity == null || quantity.compareTo(BigDecimal.ZERO) < 0) {

			throw new IllegalArgumentException("Quantity cannot be negative or missing.");
		}

		if (quantity.stripTrailingZeros().scale() > 3 || quantity.compareTo(new BigDecimal("999999999.999")) > 0) {

			throw new IllegalArgumentException("Quantity exceeds the supported precision or range.");
		}
	}

	/**
	 * Records an inventory quantity change in transaction history.
	 *
	 * @param item             the affected inventory item
	 * @param type             the inventory transaction type
	 * @param previousQuantity the quantity before the change
	 * @param newQuantity      the quantity after the change
	 * @param reason           the reason for the inventory change
	 */
	private void recordTransaction(InventoryItem item, String type, BigDecimal previousQuantity, BigDecimal newQuantity,
			String reason) {

		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

		String performedBy = authentication != null && authentication.isAuthenticated() ? authentication.getName()
				: "SYSTEM";

		InventoryTransaction transaction = new InventoryTransaction(item, type, previousQuantity, newQuantity, reason,
				performedBy);

		transactionRepository.save(transaction);
	}

	/**
	 * Retrieves inventory transaction history.
	 *
	 * @return inventory transactions in reverse chronological order
	 */
	@Transactional(readOnly = true)
	public List<InventoryTransaction> getTransactionHistory() {

		return transactionRepository.findAllByOrderByCreatedAtDesc();
	}

	/**
	 * Retrieves transaction history for an inventory item, including archived
	 * items.
	 *
	 * @param id the inventory item identifier
	 * @return transaction history for the specified item
	 */
	@Transactional(readOnly = true)
	public List<InventoryTransaction> getItemHistory(Long id) {

		return transactionRepository.findByInventoryItemIdOrderByCreatedAtDesc(id);
	}
	
	/**
	 * Prevents configuration changes to inventory items
	 * that have outstanding order reservations.
	 *
	 * @param id the inventory item identifier
	 * @throws IllegalArgumentException if the inventory item
	 *         is reserved for a pending order
	 */
	private void validateNoActiveReservations(Long id) {

	    if (reservationRepository
	            .existsByInventoryItemIdAndStatus(
	                    id, "RESERVED")) {

	        throw new IllegalArgumentException(
	                "This inventory item is reserved for "
	                + "a pending customer order.");
	    }
	}

}
