package com.cookiegram.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.cookiegram.model.Order;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findByOrderNumber(String orderNumber);

    List<Order> findByCustomer_EmailIgnoreCaseOrderByRequiredDateDesc(
            String email);

    Optional<Order> findByIdAndCustomer_EmailIgnoreCase(
            Long id,
            String email);

    Optional<Order> findByCheckoutToken(String checkoutToken);

    Optional<Order> findByStripeSessionId(String stripeSessionId);

    /**
     * Retrieves orders using optional employee filter criteria.
     *
     * @param status order status such as Pending, Preparing, or Ready
     * @param orderMethod Pickup or GTA Delivery
     * @param requiredDate required pickup or delivery date
     * @param orderNumber optional order number search
     * @return matching orders ordered by required date and time
     */
    @Query("""
        SELECT o
        FROM Order o
        WHERE (:status IS NULL OR :status = ''
               OR LOWER(o.status) = LOWER(:status))
          AND (:orderMethod IS NULL OR :orderMethod = ''
               OR LOWER(o.orderMethod) = LOWER(:orderMethod))
          AND (:requiredDate IS NULL
               OR o.requiredDate = :requiredDate)
          AND (:orderNumber IS NULL OR :orderNumber = ''
               OR LOWER(o.orderNumber)
                  LIKE LOWER(CONCAT('%', :orderNumber, '%')))
        ORDER BY o.requiredDate ASC, o.requiredTime ASC
        """)
    List<Order> findFilteredOrders(
            @Param("status") String status,
            @Param("orderMethod") String orderMethod,
            @Param("requiredDate") LocalDate requiredDate,
            @Param("orderNumber") String orderNumber);
    
    /**
     * Retrieves and locks an order during inventory
     * reservation or release.
     *
     * Prevents duplicate inventory operations for the
     * same order.
     *
     * @param id the order identifier
     * @return the locked order, if found
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(
            @Param("id") Long id);
    
    /**
     * Retrieves pending online card orders that have
     * an associated Stripe checkout session.
     *
     * @param paymentMethod the order payment method
     * @param paymentStatus the current payment status
     * @return orders requiring payment reconciliation
     */
    List<Order>
        findByPaymentMethodAndPaymentStatusAndStripeSessionIdIsNotNull(
                String paymentMethod,
                String paymentStatus);
    
    /**
     * Retrieves orders with the specified payment status.
     *
     * @param paymentStatus requested payment status
     * @return matching customer orders
     */
    List<Order> findByPaymentStatusIgnoreCase(
            String paymentStatus);

    /**
     * Retrieves orders with the specified payment method.
     *
     * @param paymentMethod requested payment method
     * @return matching customer orders
     */
    List<Order> findByPaymentMethodIgnoreCase(
            String paymentMethod);
    
    /**
     * Retrieves delivery orders assigned to a staff member.
     *
     * @param deliveryStaffId assigned delivery staff identifier
     * @return assigned orders
     */
    List<Order>
        findByDeliveryStaffIdOrderByRequiredDateAscRequiredTimeAsc(
                Long deliveryStaffId);

    /**
     * Counts nonterminal orders assigned to a staff member.
     *
     * @param staffId staff identifier
     * @return number of active assigned orders
     */
    @Query("""
        SELECT COUNT(o)
        FROM Order o
        WHERE (
            o.bakerStaffId = :staffId
            OR o.orderTakingStaffId = :staffId
            OR o.deliveryStaffId = :staffId
        )
        AND LOWER(COALESCE(o.status, '')) NOT IN
            ('completed', 'cancelled', 'payment cancelled')
        AND LOWER(COALESCE(o.paymentStatus, '')) <> 'payment cancelled'
        """)
    long countActiveAssignedOrders(
            @Param("staffId") Long staffId);
    
}