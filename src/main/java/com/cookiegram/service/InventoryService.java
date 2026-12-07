package com.cookiegram.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.cookiegram.model.InventoryItem;
import com.cookiegram.model.InventoryTransaction;
import com.cookiegram.repository.InventoryRepository;
import com.cookiegram.repository.ProductIngredientRepository;
import com.cookiegram.repository.InventoryTransactionRepository;
import com.cookiegram.repository.OrderInventoryReservationRepository;

/**
 * Provides business logic for CookieGram inventory management.
 *
 * Supports inventory creation, editing, restocking, adjustments,
 * supplier information, stock alerts and transaction history.
 *
 * Protects inventory dependencies and existing order reservations.
 *
 */
@Service
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final ProductIngredientRepository ingredientRepository;
    private final InventoryTransactionRepository transactionRepository;
    private final OrderInventoryReservationRepository reservationRepository;

    private static final Set<String> VALID_UNITS =
            Set.of("kg", "g", "L", "mL", "pieces");

    /**
     * Constructs the inventory service.
     *
     * @param inventoryRepository inventory repository
     * @param ingredientRepository product dependency repository
     * @param transactionRepository transaction history repository
     * @param reservationRepository order reservation repository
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
     * @return active inventory items
     */
    public List<InventoryItem> getAllItems() {

        return inventoryRepository.findByArchivedFalse();
    }

    /**
     * Retrieves an inventory item by identifier.
     *
     * @param id inventory item identifier
     * @return matching inventory item
     */
    public InventoryItem getItemById(Long id) {

        return inventoryRepository
                .findByIdAndArchivedFalse(id)
                .orElseThrow(() ->
                    new IllegalArgumentException(
                        "Inventory item not found."));
    }

    /**
     * Creates a new inventory item.
     *
     * @param item submitted inventory information
     * @return saved inventory item
     */
    @Transactional
    public InventoryItem addItem(InventoryItem item) {

        validateItem(item);

        if (inventoryRepository
                .findByNameIgnoreCaseAndArchivedFalse(
                        item.getName()).isPresent()) {

            throw new IllegalArgumentException(
                    "An inventory item with this name already exists.");
        }

        item.setId(null);
        item.setArchived(false);
        item.setVersion(null);

        InventoryItem saved = inventoryRepository.save(item);

        recordTransaction(
                saved,
                "INITIAL_STOCK",
                BigDecimal.ZERO,
                saved.getQuantity(),
                "Initial inventory stock");

        return saved;
    }

    /**
     * Updates an existing inventory item.
     *
     * Preserves active product dependencies and reservations.
     *
     * @param id inventory item identifier
     * @param updatedItem updated inventory details
     * @return updated inventory item
     */
    @Transactional
    public InventoryItem updateItem(
            Long id, InventoryItem updatedItem) {

        InventoryItem existing = lockItem(id);

        boolean descriptionSupplied =
                updatedItem.getDescription() != null;

        validateItem(updatedItem);

        if (!existing.getUnit().equals(updatedItem.getUnit())) {

            validateNoActiveReservations(id);

            if (ingredientRepository
                .existsByInventoryItemIdAndProductArchivedFalse(id)) {

                throw new IllegalArgumentException(
                    "Cannot change the measurement unit because "
                    + "this item is required by an active product.");
            }
        }

        boolean duplicate = getAllItems().stream()
                .anyMatch(item ->
                    !item.getId().equals(id)
                    && item.getName().equalsIgnoreCase(
                        updatedItem.getName()));

        if (duplicate) {

            throw new IllegalArgumentException(
                    "An inventory item with this name already exists.");
        }

        BigDecimal previousQuantity = existing.getQuantity();
        String previousUnit = existing.getUnit();

        existing.setName(updatedItem.getName());

        if (descriptionSupplied) {
            existing.setDescription(updatedItem.getDescription());
        }

        existing.setCategory(updatedItem.getCategory());
        existing.setUnit(updatedItem.getUnit());
        existing.setQuantity(updatedItem.getQuantity());
        existing.setLowStockThreshold(
                updatedItem.getLowStockThreshold());
        existing.setAvailable(updatedItem.isAvailable());

        InventoryItem saved = inventoryRepository.save(existing);

        if (!previousUnit.equals(saved.getUnit())) {

            recordTransaction(
                saved,
                "UNIT_CHANGE",
                saved.getQuantity(),
                saved.getQuantity(),
                "Measurement unit changed from "
                    + previousUnit + " to " + saved.getUnit()
                    + "; previous quantity: " + previousQuantity);

        } else if (previousQuantity.compareTo(
                saved.getQuantity()) != 0) {

            recordTransaction(
                    saved,
                    "UPDATE",
                    previousQuantity,
                    saved.getQuantity(),
                    "Inventory quantity updated");
        }

        return saved;
    }

    /**
     * Restocks an inventory item using the original API signature.
     *
     * @param id inventory item identifier
     * @param additionalQuantity quantity being added
     * @return updated inventory item
     */
    @Transactional
    public InventoryItem restockItem(
            Long id, BigDecimal additionalQuantity) {

        return restockItem(
                id, additionalQuantity,
                null, null, null, null, null);
    }

    /**
     * Restocks inventory and records supplier, date and notes.
     *
     * @param id inventory item identifier
     * @param additionalQuantity quantity being added
     * @param supplier optional supplier name
     * @param restockDate optional stock receipt date
     * @param reason optional restock reason
     * @param notes optional transaction notes
     * @param unit optional submitted measurement unit
     * @return updated inventory item
     */
    @Transactional
    public InventoryItem restockItem(
            Long id,
            BigDecimal additionalQuantity,
            String supplier,
            LocalDate restockDate,
            String reason,
            String notes,
            String unit) {

        InventoryItem item = lockItem(id);

        validateUnit(item, unit);
        validateQuantity(additionalQuantity);

        if (additionalQuantity.compareTo(BigDecimal.ZERO) <= 0) {

            throw new IllegalArgumentException(
                    "Restock quantity must be greater than zero.");
        }

        LocalDate today =
                LocalDate.now(ZoneId.of("America/Toronto"));

        LocalDate effectiveDate =
                restockDate == null ? today : restockDate;

        if (effectiveDate.isAfter(today)) {

            throw new IllegalArgumentException(
                    "Restock date cannot be in the future.");
        }

        supplier = validateText(supplier, 255, "Supplier");
        notes = validateText(notes, 1000, "Notes");
        reason = validateText(reason, 1000, "Reason");

        BigDecimal previousQuantity = item.getQuantity();

        BigDecimal updatedQuantity =
                previousQuantity.add(additionalQuantity);

        validateQuantity(updatedQuantity);

        item.setQuantity(updatedQuantity);

        InventoryItem saved = inventoryRepository.save(item);

        recordTransaction(
                saved,
                "RESTOCK",
                previousQuantity,
                updatedQuantity,
                reason == null
                    ? "Additional stock received" : reason,
                notes,
                supplier,
                effectiveDate);

        return saved;
    }

    /**
     * Adjusts stock using the original API signature.
     *
     * @param id inventory item identifier
     * @param adjustment positive or negative adjustment
     * @return updated inventory item
     */
    @Transactional
    public InventoryItem adjustStock(
            Long id, BigDecimal adjustment) {

        return adjustStock(
                id, adjustment, null, null, null);
    }

    /**
     * Adjusts inventory and records the adjustment reason and notes.
     *
     * @param id inventory item identifier
     * @param adjustment positive or negative adjustment
     * @param reason optional adjustment reason
     * @param notes optional transaction notes
     * @param unit optional measurement unit
     * @return updated inventory item
     */
    @Transactional
    public InventoryItem adjustStock(
            Long id,
            BigDecimal adjustment,
            String reason,
            String notes,
            String unit) {

        InventoryItem item = lockItem(id);

        validateUnit(item, unit);

        if (adjustment == null ||
                adjustment.compareTo(BigDecimal.ZERO) == 0) {

            throw new IllegalArgumentException(
                    "A non-zero adjustment is required.");
        }

        validateQuantity(adjustment.abs());

        reason = validateText(reason, 1000, "Reason");
        notes = validateText(notes, 1000, "Notes");

        BigDecimal previousQuantity = item.getQuantity();

        BigDecimal updatedQuantity =
                previousQuantity.add(adjustment);

        validateQuantity(updatedQuantity);

        item.setQuantity(updatedQuantity);

        InventoryItem saved = inventoryRepository.save(item);

        recordTransaction(
                saved,
                "ADJUSTMENT",
                previousQuantity,
                updatedQuantity,
                reason == null
                    ? "Manual inventory stock adjustment" : reason,
                notes,
                null,
                null);

        return saved;
    }

    /**
     * Archives an inventory item while protecting dependencies.
     *
     * @param id inventory item identifier
     */
    @Transactional
    public void removeItem(Long id) {

        InventoryItem item = lockItem(id);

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
     * Retrieves items requiring stock attention.
     *
     * @return low-stock and out-of-stock items
     */
    public List<InventoryItem> getStockAlerts() {

        return getAllItems().stream()
                .filter(item ->
                    !"IN_STOCK".equals(item.getStockStatus()))
                .toList();
    }

    /**
     * Calculates inventory summary counts.
     *
     * @return inventory summary information
     */
    public Map<String, Long> getInventorySummary() {

        List<InventoryItem> items = getAllItems();

        long inStock = items.stream()
                .filter(item ->
                    "IN_STOCK".equals(item.getStockStatus()))
                .count();

        long lowStock = items.stream()
                .filter(item ->
                    "LOW_STOCK".equals(item.getStockStatus()))
                .count();

        long outOfStock = items.stream()
                .filter(item ->
                    "OUT_OF_STOCK".equals(item.getStockStatus()))
                .count();

        long unavailable = items.stream()
                .filter(item -> !item.isAvailable())
                .count();

        return Map.of(
                "totalItems", (long) items.size(),
                "inStock", inStock,
                "lowStock", lowStock,
                "outOfStock", outOfStock,
                "unavailable", unavailable);
    }

    /**
     * Retrieves and locks an inventory item for stock updates.
     *
     * @param id inventory item identifier
     * @return locked inventory item
     */
    private InventoryItem lockItem(Long id) {

        return inventoryRepository.findByIdForUpdate(id)
                .filter(item -> !item.isArchived())
                .orElseThrow(() ->
                    new IllegalArgumentException(
                        "Inventory item not found."));
    }

    /**
     * Validates required inventory information.
     *
     * @param item inventory item
     */
    private void validateItem(InventoryItem item) {

        if (item.getName() == null ||
                item.getName().isBlank()) {

            throw new IllegalArgumentException(
                    "Inventory item name is required.");
        }

        if (item.getCategory() == null ||
                item.getCategory().isBlank()) {

            throw new IllegalArgumentException(
                    "Inventory category is required.");
        }

        if (item.getUnit() == null ||
                !VALID_UNITS.contains(item.getUnit().trim())) {

            throw new IllegalArgumentException(
                    "Invalid measurement unit.");
        }

        validateQuantity(item.getQuantity());
        validateQuantity(item.getLowStockThreshold());

        item.setName(item.getName().trim());
        item.setCategory(item.getCategory().trim());
        item.setUnit(item.getUnit().trim());

        item.setDescription(
                validateText(item.getDescription(),
                        1000, "Description"));

        if (item.getName().length() > 255 ||
                item.getCategory().length() > 255) {

            throw new IllegalArgumentException(
                    "Inventory information exceeds the allowed length.");
        }
    }

    /**
     * Validates a non-negative inventory quantity.
     *
     * @param quantity inventory quantity
     */
    private void validateQuantity(BigDecimal quantity) {

        if (quantity == null ||
                quantity.compareTo(BigDecimal.ZERO) < 0) {

            throw new IllegalArgumentException(
                    "Quantity cannot be negative or missing.");
        }

        if (quantity.stripTrailingZeros().scale() > 3 ||
                quantity.compareTo(
                    new BigDecimal("999999999.999")) > 0) {

            throw new IllegalArgumentException(
                    "Quantity exceeds the supported precision or range.");
        }
    }

    /**
     * Validates optional inventory text.
     *
     * @param value submitted text
     * @param maximumLength permitted character count
     * @param fieldName field being validated
     * @return validated text or null
     */
    private String validateText(
            String value, int maximumLength,
            String fieldName) {

        if (value == null || value.isBlank()) {
            return null;
        }

        String trimmed = value.trim();

        if (trimmed.length() > maximumLength) {

            throw new IllegalArgumentException(
                    fieldName + " cannot exceed "
                    + maximumLength + " characters.");
        }

        return trimmed;
    }

    /**
     * Ensures the submitted measurement unit matches the item.
     *
     * @param item inventory item
     * @param unit optional submitted unit
     */
    private void validateUnit(
            InventoryItem item, String unit) {

        if (unit != null &&
                !item.getUnit().equals(unit.trim())) {

            throw new IllegalArgumentException(
                    "Measurement unit does not match the inventory item.");
        }
    }

    /**
     * Records an inventory transaction without optional metadata.
     *
     * @param item affected inventory item
     * @param type transaction type
     * @param previousQuantity previous quantity
     * @param newQuantity updated quantity
     * @param reason transaction reason
     */
    private void recordTransaction(
            InventoryItem item,
            String type,
            BigDecimal previousQuantity,
            BigDecimal newQuantity,
            String reason) {

        recordTransaction(
                item, type, previousQuantity,
                newQuantity, reason, null, null, null);
    }

    /**
     * Records an inventory transaction with optional metadata.
     *
     * @param item affected inventory item
     * @param type transaction type
     * @param previousQuantity previous quantity
     * @param newQuantity updated quantity
     * @param reason transaction reason
     * @param notes optional notes
     * @param supplier optional supplier
     * @param restockDate optional receipt date
     */
    private void recordTransaction(
            InventoryItem item,
            String type,
            BigDecimal previousQuantity,
            BigDecimal newQuantity,
            String reason,
            String notes,
            String supplier,
            LocalDate restockDate) {

        Authentication authentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        String performedBy =
                authentication != null &&
                authentication.isAuthenticated()
                    ? authentication.getName()
                    : "SYSTEM";

        InventoryTransaction transaction =
                new InventoryTransaction(
                        item,
                        type,
                        previousQuantity,
                        newQuantity,
                        reason,
                        performedBy);

        transaction.setNotes(notes);
        transaction.setSupplier(supplier);
        transaction.setRestockDate(restockDate);

        transactionRepository.save(transaction);
    }

    /**
     * Retrieves complete inventory transaction history.
     *
     * @return inventory transaction history
     */
    @Transactional(readOnly = true)
    public List<InventoryTransaction> getTransactionHistory() {

        return transactionRepository
                .findAllByOrderByCreatedAtDesc();
    }

    /**
     * Retrieves transaction history for an individual item.
     *
     * @param id inventory item identifier
     * @return matching transaction history
     */
    @Transactional(readOnly = true)
    public List<InventoryTransaction> getItemHistory(Long id) {

        return transactionRepository
                .findByInventoryItemIdOrderByCreatedAtDesc(id);
    }

    /**
     * Protects outstanding inventory reservations.
     *
     * @param id inventory item identifier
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