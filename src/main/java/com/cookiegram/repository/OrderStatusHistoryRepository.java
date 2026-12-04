package com.cookiegram.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.cookiegram.model.OrderStatusHistory;

/**
 * Provides database access for order status history.
 *
 * Supports historical tracking of customer orders
 * and owner-side status modifications.
 *
 */
@Repository
public interface OrderStatusHistoryRepository
        extends JpaRepository<OrderStatusHistory, Long> {

    /**
     * Retrieves the status history of a specific order.
     *
     * @param orderId the order identifier
     * @return status history in reverse chronological order
     */
    List<OrderStatusHistory>
        findByOrderIdOrderByChangedAtDesc(Long orderId);

    /**
     * Retrieves all recorded order status changes.
     *
     * @return order status history in reverse
     *         chronological order
     */
    List<OrderStatusHistory>
        findAllByOrderByChangedAtDesc();
}
