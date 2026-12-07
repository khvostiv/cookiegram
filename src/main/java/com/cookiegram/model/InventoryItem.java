package com.cookiegram.model;

import java.math.BigDecimal;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents an inventory item used by CookieGram.
 *
 * Supports ingredients, packaging materials, descriptions,
 * stock quantities and configurable low-stock thresholds.
 *
 */
@Entity
@Table(name = "inventory_items")
@Data
@NoArgsConstructor
public class InventoryItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Prevents conflicting simultaneous inventory updates.
     */
    @Version
    @Column(nullable = false,
            columnDefinition = "bigint default 0")
    private Long version;

    @Column(nullable = false)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false)
    private String category;

    @Column(nullable = false)
    private String unit;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal quantity = BigDecimal.ZERO;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal lowStockThreshold = BigDecimal.ZERO;

    @Column(nullable = false,
            columnDefinition = "boolean default true")
    private boolean available = true;

    @Column(nullable = false,
            columnDefinition = "boolean default false")
    private boolean archived = false;

    /**
     * Calculates the current inventory stock status.
     *
     * @return current stock status
     */
    @Transient
    public String getStockStatus() {

        if (quantity.compareTo(BigDecimal.ZERO) <= 0) {
            return "OUT_OF_STOCK";
        }

        if (quantity.compareTo(lowStockThreshold) < 0) {
            return "LOW_STOCK";
        }

        return "IN_STOCK";
    }
}