package com.cookiegram.service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cookiegram.model.InventoryItem;
import com.cookiegram.model.InventoryTransaction;
import com.cookiegram.model.OrderInventoryReservation;
import com.cookiegram.model.Product;
import com.cookiegram.model.ProductIngredient;

import com.cookiegram.repository.InventoryRepository;
import com.cookiegram.repository.InventoryTransactionRepository;
import com.cookiegram.repository.OrderInventoryReservationRepository;
import com.cookiegram.repository.OrderRepository;
import com.cookiegram.repository.ProductIngredientRepository;
import com.cookiegram.repository.ProductRepository;

/**
 * Manages inventory reservations for Cookiegram orders.
 *
 * Provides transactional stock allocation, reservation
 * confirmation, stock restoration, and inventory history.
 *
 */
@Service
public class OrderInventoryService {

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final ProductIngredientRepository ingredientRepository;
    private final OrderInventoryReservationRepository reservationRepository;
    private final InventoryTransactionRepository transactionRepository;

    /**
     * Constructs the order inventory service.
     *
     * @param orderRepository repository for customer orders
     * @param productRepository repository for products
     * @param inventoryRepository repository for inventory
     * @param ingredientRepository repository for product requirements
     * @param reservationRepository repository for stock reservations
     * @param transactionRepository repository for inventory history
     */
    public OrderInventoryService(
            OrderRepository orderRepository,
            ProductRepository productRepository,
            InventoryRepository inventoryRepository,
            ProductIngredientRepository ingredientRepository,
            OrderInventoryReservationRepository reservationRepository,
            InventoryTransactionRepository transactionRepository) {

        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.ingredientRepository = ingredientRepository;
        this.reservationRepository = reservationRepository;
        this.transactionRepository = transactionRepository;
    }

    /**
     * Reserves inventory required to fulfil an order.
     *
     * Inventory quantities are deducted immediately to
     * prevent the same stock from being allocated twice.
     *
     * @param orderId the saved order identifier
     * @param productId the ordered product identifier
     * @param quantity the number of products ordered
     * @throws IllegalArgumentException if information is invalid
     *         or sufficient stock is unavailable
     * @throws IllegalStateException if the reservation was released
     */
    @Transactional
    public void reserveStock(
            Long orderId, Long productId, int quantity) {

        if (quantity <= 0) {
            throw new IllegalArgumentException(
                    "Order quantity must be greater than zero.");
        }

        lockOrder(orderId);

        List<OrderInventoryReservation> existing =
                reservationRepository
                    .findByOrderIdForUpdate(orderId);

        if (!existing.isEmpty()) {

            if (existing.stream().anyMatch(
                    r -> "RELEASED".equals(r.getStatus()))) {

                throw new IllegalStateException(
                        "This order reservation has been released.");
            }

            return;
        }

        Product product = productRepository
                .findByIdAndArchivedFalse(productId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Product not found."));

        if (!product.isAvailable()) {
            throw new IllegalArgumentException(
                    "This product is currently unavailable.");
        }

        List<ProductIngredient> ingredients =
                ingredientRepository.findByProductId(productId)
                    .stream()
                    .sorted(Comparator.comparing(
                        ingredient ->
                            ingredient.getInventoryItem().getId()))
                    .toList();

        for (ProductIngredient ingredient : ingredients) {

            Long itemId = ingredient.getInventoryItem().getId();

            InventoryItem item = lockInventoryItem(itemId);

            BigDecimal required =
                    ingredient.getQuantityRequired()
                        .multiply(BigDecimal.valueOf(quantity));

            if (required.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalStateException(
                        "Invalid product inventory requirement.");
            }

            if (item.isArchived()
                    || !item.isAvailable()
                    || item.getQuantity().compareTo(required) < 0) {

                throw new IllegalArgumentException(
                        "Insufficient inventory for "
                        + item.getName() + ".");
            }

            BigDecimal previousQuantity = item.getQuantity();

            BigDecimal newQuantity =
                    previousQuantity.subtract(required);

            item.setQuantity(newQuantity);

            inventoryRepository.save(item);

            OrderInventoryReservation reservation =
                    new OrderInventoryReservation(
                            orderId, item, required);

            reservationRepository.save(reservation);

            recordTransaction(
                    item,
                    "ORDER_RESERVATION",
                    previousQuantity,
                    newQuantity,
                    "Inventory reserved for order " + orderId);
        }
    }

    /**
     * Confirms inventory reservations for an accepted order.
     *
     * Stock is not deducted again because it was already
     * deducted when the reservation was created.
     *
     * @param orderId the order identifier
     * @throws IllegalStateException if stock was already released
     */
    @Transactional
    public void confirmStock(Long orderId) {

        lockOrder(orderId);

        List<OrderInventoryReservation> reservations =
                reservationRepository
                    .findByOrderIdForUpdate(orderId);

        for (OrderInventoryReservation reservation : reservations) {

            if ("RELEASED".equals(reservation.getStatus())) {

                throw new IllegalStateException(
                        "Cannot confirm a released reservation.");
            }

            if ("RESERVED".equals(reservation.getStatus())) {

                reservation.setStatus("CONFIRMED");

                reservationRepository.save(reservation);
            }
        }
    }


	/**
	 * Releases pending inventory reservations for an order
	 * that did not proceed.
	 *
	 * Confirmed inventory allocations remain unchanged.
	 *
	 * @param orderId the order identifier
	 */
	@Transactional
	public void releaseReservedStock(Long orderId) {
	
	    restoreStock(orderId, false);
	}

	/**
	 * Restores reserved and confirmed inventory allocations
	 * for an eligible cancelled order.
	 *
	 * Must only be called after cancellation eligibility,
	 * authorization and payment conditions are verified.
	 *
	 * @param orderId the cancelled order identifier
	 */
	@Transactional
	public void restoreCancelledOrderStock(Long orderId) {
	
	    restoreStock(orderId, true);
	}
	
	/**
	 * Restores inventory using the original reservation
	 * quantities and units.
	 *
	 * Prevents duplicate stock restoration and records
	 * inventory transaction history.
	 *
	 * @param orderId the order identifier
	 * @param includeConfirmed whether confirmed allocations
	 *        should also be restored
	 * @throws IllegalStateException if inventory cannot
	 *         safely be restored
	 */
	private void restoreStock(
	        Long orderId,
	        boolean includeConfirmed) {
	
	    lockOrder(orderId);
	
	    List<OrderInventoryReservation> reservations =
	            reservationRepository
	                .findByOrderIdForUpdate(orderId)
	                .stream()
	                .sorted(Comparator.comparing(
	                    OrderInventoryReservation::getInventoryItemId))
	                .toList();
	
	    for (OrderInventoryReservation reservation : reservations) {
	
	        boolean reserved =
	                "RESERVED".equals(reservation.getStatus());
	
	        boolean confirmed =
	                "CONFIRMED".equals(reservation.getStatus());
	
	        // Skip already released or ineligible reservations.
	        if (!reserved && !(includeConfirmed && confirmed)) {
	            continue;
	        }
	
	        InventoryItem item = lockInventoryItem(
	                reservation.getInventoryItemId());
	
	        if (item.isArchived()
	                || !item.getUnit().equals(reservation.getUnit())) {
	
	            throw new IllegalStateException(
	                    "Inventory configuration has changed. "
	                    + "Manual review is required.");
	        }
	
	        BigDecimal previousQuantity = item.getQuantity();
	
	        BigDecimal newQuantity = previousQuantity.add(
	                reservation.getReservedQuantity());
	
	        if (newQuantity.compareTo(
	                new BigDecimal("999999999.999")) > 0) {
	
	            throw new IllegalStateException(
	                    "Restored quantity exceeds supported range.");
	        }
	
	        item.setQuantity(newQuantity);
	
	        inventoryRepository.save(item);
	
	        reservation.setStatus("RELEASED");
	
	        reservationRepository.save(reservation);
	
	        recordTransaction(
	                item,
	                "ORDER_RESTORE",
	                previousQuantity,
	                newQuantity,
	                includeConfirmed
	                    ? "Inventory restored for cancelled order "
	                        + orderId
	                    : "Reservation released for order "
	                        + orderId);
	    }
	}

    /**
     * Retrieves the inventory reservations for an order.
     *
     * @param orderId the order identifier
     * @return list of inventory reservation records
     */
    @Transactional(readOnly = true)
    public List<OrderInventoryReservation> getReservations(
            Long orderId) {

        return reservationRepository.findByOrderId(orderId);
    }

    /**
     * Locks an existing order during inventory operations.
     *
     * @param orderId the order identifier
     * @throws IllegalArgumentException if the order is not found
     */
    private void lockOrder(Long orderId) {

        orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Order not found."));
    }

    /**
     * Retrieves and locks an inventory item.
     *
     * @param itemId the inventory item identifier
     * @return locked inventory item
     * @throws IllegalArgumentException if the item is not found
     */
    private InventoryItem lockInventoryItem(Long itemId) {

        return inventoryRepository.findByIdForUpdate(itemId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Inventory item not found."));
    }

    /**
     * Records an order-related inventory quantity change.
     *
     * @param item the affected inventory item
     * @param type the inventory transaction type
     * @param previousQuantity quantity before the change
     * @param newQuantity quantity after the change
     * @param reason reason for the inventory change
     */
    private void recordTransaction(
            InventoryItem item,
            String type,
            BigDecimal previousQuantity,
            BigDecimal newQuantity,
            String reason) {

        Authentication authentication =
                SecurityContextHolder.getContext()
                    .getAuthentication();

        String performedBy =
                authentication != null
                && authentication.isAuthenticated()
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

        transactionRepository.save(transaction);
    }


/** Resizes a confirmed unpaid pickup allocation using its original per-unit ingredient snapshot.
 * @param orderId locked order identifier
 * @param productName saved product name
 * @param previousQuantity original order quantity
 * @param requestedQuantity proposed order quantity
 */
@Transactional
public void resizeConfirmedPickupStock(Long orderId,String productName,int previousQuantity,int requestedQuantity) {
    if(previousQuantity<1||requestedQuantity<1)throw new IllegalArgumentException("Invalid order quantity.");
    if(previousQuantity==requestedQuantity)return;
    lockOrder(orderId);
    Product product=productRepository.findByNameIgnoreCase(productName).filter(p->!p.isArchived()).orElseThrow(()->new IllegalArgumentException("Original product is unavailable."));
    if(requestedQuantity>previousQuantity&&!product.isAvailable())throw new IllegalArgumentException("Product is currently unavailable.");
    var allocations=reservationRepository.findByOrderIdForUpdate(orderId).stream().sorted(Comparator.comparing(OrderInventoryReservation::getInventoryItemId)).toList();
    if(allocations.isEmpty()&&!ingredientRepository.findByProductId(product.getId()).isEmpty())throw new IllegalStateException("Original inventory allocation is missing. Manual review required.");
    for(OrderInventoryReservation allocation:allocations){
        if(!"CONFIRMED".equals(allocation.getStatus()))throw new IllegalStateException("Only confirmed allocations can be resized.");
        InventoryItem item=lockInventoryItem(allocation.getInventoryItemId());
        if(item.isArchived()||!item.getUnit().equals(allocation.getUnit()))throw new IllegalStateException("Inventory configuration changed. Manual review required.");
        BigDecimal revised;
        try { revised=allocation.getReservedQuantity().divide(BigDecimal.valueOf(previousQuantity)).multiply(BigDecimal.valueOf(requestedQuantity)).setScale(3,java.math.RoundingMode.UNNECESSARY); }
        catch(ArithmeticException e){throw new IllegalStateException("Original allocation cannot be resized exactly.",e);}
        BigDecimal difference=revised.subtract(allocation.getReservedQuantity());
        BigDecimal before=item.getQuantity();BigDecimal after=before.subtract(difference);
        if(after.signum()<0||(difference.signum()>0&&!item.isAvailable()))throw new IllegalArgumentException("Insufficient available stock for "+item.getName()+".");
        if(after.compareTo(new BigDecimal("999999999.999"))>0)throw new IllegalStateException("Inventory quantity exceeds supported range.");
        item.setQuantity(after);inventoryRepository.save(item);allocation.setReservedQuantity(revised);reservationRepository.save(allocation);
        if(difference.signum()!=0)recordTransaction(item,difference.signum()>0?"ORDER_RESERVATION":"ORDER_RESTORE",before,after,"Order quantity changed for order "+orderId);
    }
}

}
