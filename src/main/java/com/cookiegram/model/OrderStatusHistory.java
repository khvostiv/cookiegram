package com.cookiegram.model;

import java.time.Instant;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a historical status change for a Cookiegram order.
 *
 * Records the previous status, updated status, responsible
 * user, reason for the change, and modification timestamp.
 *
 */
@Entity
@Table(name = "order_status_history")
@Data
@NoArgsConstructor
public class OrderStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long orderId;

    @Column(nullable = false)
    private String orderNumber;

    private String previousStatus;

    @Column(nullable = false)
    private String newStatus;

    @Column(length = 1000)
    private String reason;

    @Column(nullable = false)
    private String changedBy;

    @Column(nullable = false, updatable = false)
    private Instant changedAt = Instant.now();

    /**
     * Constructs an order status history record.
     *
     * @param orderId identifier of the associated order
     * @param orderNumber customer-facing order number
     * @param previousStatus previous order status
     * @param newStatus updated order status
     * @param reason reason for the status change
     * @param changedBy user responsible for the change
     */
    public OrderStatusHistory(
            Long orderId,
            String orderNumber,
            String previousStatus,
            String newStatus,
            String reason,
            String changedBy) {

        this.orderId = orderId;
        this.orderNumber = orderNumber;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.reason = reason;
        this.changedBy = changedBy;
        this.changedAt = Instant.now();
    }
}
