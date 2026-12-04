package com.cookiegram.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a promotion or flash sale offered by Cookiegram.
 *
 * Supports configurable discounts, applicable products,
 * scheduled validity periods, activation, and deactivation.
 *
 */
@Entity
@Table(name = "promotions")
@Data
@NoArgsConstructor
public class Promotion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String promotionType;

    @Column(length = 2000)
    private String description;

    @Column(nullable = false)
    private String discountType;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal discountValue;

    @Column(nullable = false)
    private LocalDateTime startDateTime;

    @Column(nullable = false)
    private LocalDateTime endDateTime;

    @Column(nullable = false)
    private boolean active = false;

    @Column(nullable = false)
    private boolean archived = false;

    @Column(nullable = false)
    private boolean allProducts = false;

    @ElementCollection
    @CollectionTable(
        name = "promotion_products",
        joinColumns = @JoinColumn(name = "promotion_id")
    )
    @Column(name = "product_id", nullable = false)
    private Set<Long> productIds = new HashSet<>();

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @Version
    private Long version;

    /**
     * Updates the modification timestamp before saving
     * changes to an existing promotion.
     */
    @PreUpdate
    public void updateTimestamp() {
        updatedAt = LocalDateTime.now();
    }

    /**
     * Determines whether the promotion is currently valid.
     *
     * @return true if activated, not archived, and within
     *         its configured validity period
     */
    @Transient
    public boolean isCurrentlyValid() {

        LocalDateTime now = LocalDateTime.now(
                java.time.ZoneId.of("America/Toronto"));

        return active
                && !archived
                && startDateTime != null
                && endDateTime != null
                && !now.isBefore(startDateTime)
                && now.isBefore(endDateTime);
    }

    /**
     * Calculates the current promotion status.
     *
     * @return current promotion status
     */
    @Transient
    public String getPromotionStatus() {

        LocalDateTime now = LocalDateTime.now(
                java.time.ZoneId.of("America/Toronto"));

        if (archived) {
            return "ARCHIVED";
        }

        if (!active) {
            return "INACTIVE";
        }

        if (startDateTime == null || endDateTime == null) {
            return "INVALID";
        }

        if (now.isBefore(startDateTime)) {
            return "SCHEDULED";
        }

        if (!now.isBefore(endDateTime)) {
            return "EXPIRED";
        }

        return "ACTIVE";
    }
}
