package com.cookiegram.repository;

import java.util.List;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.cookiegram.model.OrderInventoryReservation;

/**
 * Provides database access for order inventory reservations.
 *
 * Supports reservation retrieval, duplicate prevention,
 * and transactional locking during reservation updates.
 *
 */
@Repository
public interface OrderInventoryReservationRepository
        extends JpaRepository<OrderInventoryReservation, Long> {

    /**
     * Retrieves all inventory reservations for an order.
     *
     * @param orderId the order identifier
     * @return list of associated reservations
     */
    List<OrderInventoryReservation> findByOrderId(Long orderId);

    /**
     * Checks whether an order already has inventory reservations.
     *
     * @param orderId the order identifier
     * @return true if reservations already exist
     */
    boolean existsByOrderId(Long orderId);

    /**
     * Retrieves and locks reservations for an order.
     *
     * Must be called inside an active database transaction.
     *
     * @param orderId the order identifier
     * @return locked inventory reservation records
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT r FROM OrderInventoryReservation r
        WHERE r.orderId = :orderId
        ORDER BY r.inventoryItemId
        """)
    List<OrderInventoryReservation> findByOrderIdForUpdate(
            @Param("orderId") Long orderId);

    /**
     * Checks whether an inventory item has reservations
     * with the specified status.
     *
     * @param inventoryItemId the inventory item identifier
     * @param status the reservation status
     * @return true if matching reservations exist
     */
    boolean existsByInventoryItemIdAndStatus(
            Long inventoryItemId, String status);
}
