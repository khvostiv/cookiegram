package com.cookiegram.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.cookiegram.model.Order;
import jakarta.persistence.LockModeType;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findByOrderNumber(String orderNumber);

    List<Order> findByCustomer_EmailIgnoreCaseOrderByRequiredDateDesc(
            String email);

    Optional<Order> findByIdAndCustomer_EmailIgnoreCase(
            Long id,
            String email);

    Optional<Order> findByCheckoutToken(String checkoutToken);

    /**
     * Locks an existing checkout before comparing or replacing its submitted details.
     * @param checkoutToken scoped checkout token
     * @return matching locked order, if one exists
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.checkoutToken = :checkoutToken")
    Optional<Order> findByCheckoutTokenForUpdate(@Param("checkoutToken") String checkoutToken);

    Optional<Order> findByStripeSessionId(String stripeSessionId);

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

    @Query("""
        SELECT o
        FROM Order o
        WHERE o.bakerStaffId = :staffId
          AND (:status IS NULL OR :status = ''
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
    List<Order> findFilteredBakerOrders(
            @Param("staffId") Long staffId,
            @Param("status") String status,
            @Param("orderMethod") String orderMethod,
            @Param("requiredDate") LocalDate requiredDate,
            @Param("orderNumber") String orderNumber);

    Optional<Order> findByIdAndBakerStaffId(
            Long id,
            Long bakerStaffId);

    List<Order>
        findByBakerStaffIdOrderByRequiredDateAscRequiredTimeAsc(
                Long bakerStaffId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(
            @Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT o
        FROM Order o
        WHERE o.id = :id
          AND o.bakerStaffId = :staffId
        """)
    Optional<Order> findAssignedBakerOrderForUpdate(
            @Param("id") Long id,
            @Param("staffId") Long staffId);

    List<Order>
        findByPaymentMethodAndPaymentStatusAndStripeSessionIdIsNotNull(
                String paymentMethod,
                String paymentStatus);

    List<Order> findByPaymentStatusIgnoreCase(
            String paymentStatus);

    List<Order> findByPaymentMethodIgnoreCase(
            String paymentMethod);

    List<Order>
        findByDeliveryStaffIdOrderByRequiredDateAscRequiredTimeAsc(
                Long deliveryStaffId);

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