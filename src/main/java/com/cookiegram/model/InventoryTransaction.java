package com.cookiegram.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a historical inventory quantity change.
 *
 * Records quantities, reasons, notes, supplier information,
 * restock dates and the responsible user.
 *
 */
@Entity
@Table(name = "inventory_transactions")
@Data
@NoArgsConstructor
public class InventoryTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long inventoryItemId;

    @Column(nullable = false)
    private String itemName;

    @Column(nullable = false)
    private String unit;

    @Column(nullable = false)
    private String transactionType;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal previousQuantity;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal newQuantity;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal quantityChanged;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(length = 1000)
    private String notes;

    @Column(length = 255)
    private String supplier;

    /**
     * Actual date on which stock was received.
     */
    private LocalDate restockDate;

    @Column(nullable = false)
    private String performedBy;

    /**
     * Actual system timestamp of the recorded transaction.
     */
    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    /**
     * Constructs an inventory transaction record.
     *
     * @param item affected inventory item
     * @param transactionType type of stock change
     * @param previousQuantity quantity before the change
     * @param newQuantity quantity after the change
     * @param reason reason for the change
     * @param performedBy responsible user
     */
    public InventoryTransaction(
            InventoryItem item,
            String transactionType,
            BigDecimal previousQuantity,
            BigDecimal newQuantity,
            String reason,
            String performedBy) {

        this.inventoryItemId = item.getId();
        this.itemName = item.getName();
        this.unit = item.getUnit();
        this.transactionType = transactionType;
        this.previousQuantity = previousQuantity;
        this.newQuantity = newQuantity;
        this.quantityChanged =
                newQuantity.subtract(previousQuantity);
        this.reason = reason;
        this.performedBy = performedBy;
        this.createdAt = Instant.now();
    }
}