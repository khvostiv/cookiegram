package com.cookiegram.model;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents inventory reserved for a customer order.
 *
 * Stores the exact inventory quantities allocated to an
 * order to support stock deduction, payment confirmation,
 * and eligible stock restoration.
 *
 */
@Entity
@Table(
    name = "order_inventory_reservations",
    uniqueConstraints = {
        @UniqueConstraint(
            columnNames = {"order_id", "inventory_item_id"}
        )
    }
)
@Data
@NoArgsConstructor
public class OrderInventoryReservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "inventory_item_id", nullable = false)
    private Long inventoryItemId;

    @Column(nullable = false)
    private String itemName;

    @Column(nullable = false)
    private String unit;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal reservedQuantity;

    @Column(nullable = false)
    private String status = "RESERVED";

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    @Version
    private Long version;

    /**
     * Constructs an inventory reservation for an order.
     *
     * @param orderId identifier of the associated order
     * @param item inventory item being reserved
     * @param reservedQuantity quantity allocated to the order
     */
    public OrderInventoryReservation(
            Long orderId,
            InventoryItem item,
            BigDecimal reservedQuantity) {

        this.orderId = orderId;
        this.inventoryItemId = item.getId();
        this.itemName = item.getName();
        this.unit = item.getUnit();
        this.reservedQuantity = reservedQuantity;
        this.status = "RESERVED";
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    /**
     * Updates the reservation modification timestamp
     * before the database record is updated.
     */
    @PreUpdate
    public void updateTimestamp() {
        updatedAt = Instant.now();
    }
}
