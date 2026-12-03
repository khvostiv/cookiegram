package com.cookiegram.model;

import java.math.BigDecimal;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents an inventory requirement for a Cookiegram product.
 *
 * Defines the quantity of an ingredient or packaging
 * material required to prepare one unit of a product.
 *
 */
@Entity
@Table(
    name = "product_ingredients",
    uniqueConstraints = {
        @UniqueConstraint(
            columnNames = {"product_id", "inventory_item_id"}
        )
    }
)
@Data
@NoArgsConstructor
public class ProductIngredient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inventory_item_id", nullable = false)
    private InventoryItem inventoryItem;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal quantityRequired;

    /**
     * Constructs a product inventory requirement.
     *
     * @param product the associated product
     * @param inventoryItem the required inventory item
     * @param quantityRequired the quantity required per product,
     *        expressed in the inventory item's measurement unit
     */
    public ProductIngredient(
            Product product,
            InventoryItem inventoryItem,
            BigDecimal quantityRequired) {

        this.product = product;
        this.inventoryItem = inventoryItem;
        this.quantityRequired = quantityRequired;
    }
}
