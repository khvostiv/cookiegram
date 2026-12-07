package com.cookiegram.model;

import java.math.BigDecimal;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a product available in the Cookiegram catalogue.
 *
 * Stores product details, pricing, category, photo information,
 * and availability status.
 *
 * Supports soft deletion to preserve historical order records.
 *
 */
@Entity
@Table(name = "products")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(nullable = false)
    private boolean available = true;
    
    /**
     * Stores the reason for the most recent manual
     * product availability change.
     */
    @Column(length = 500)
    private String availabilityReason;

    private String category;

    private String photoUrl;

    private String altText;

    /**
     * Indicates whether the product has been archived.
     * Archived products cannot be ordered but remain
     * stored to preserve historical records.
     */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean archived = false;
    /**
     * Constructs a product using its basic information.
     *
     * Maintains compatibility with existing product initialization.
     *
     * @param id the unique product identifier
     * @param name the product name
     * @param description the product description
     * @param price the product price
     * @param available whether the product is available for ordering
     */
    public Product(Long id, String name, String description,
                   BigDecimal price, boolean available) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.price = price;
        this.available = available;
    }
}
