package com.cookiegram.model;

import java.math.BigDecimal;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents configurable business settings for Cookiegram.
 *
 * Supports payment calculations, ordering availability,
 * business contact information, business descriptions,
 * and branding.
 *
 */
@Entity
@Table(name = "business_settings")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BusinessSettings {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal deliveryFee;

    @Column(nullable = false, precision = 5, scale = 4)
    private BigDecimal hstRate;

    @Column(nullable = false,
            columnDefinition = "varchar(255) default 'Cookiegram'")
    private String businessName = "Cookiegram";

    @Column(nullable = false,
            columnDefinition = "boolean default true")
    private boolean acceptingOrders = true;

    @Column(length = 1000)
    private String closureMessage;

    @Column(nullable = false,
            columnDefinition =
                "varchar(255) default 'America/Toronto'")
    private String timeZone = "America/Toronto";

    private String email;

    private String phone;

    @Column(length = 1000)
    private String address;

    @Column(length = 5000)
    private String aboutBusiness;

    private String logoUrl;

    private String instagramUrl;

    private String facebookUrl;

    private String websiteUrl;

    /**
     * Constructs business settings using the original
     * payment configuration parameters.
     *
     * Preserves compatibility with existing application
     * code and automated tests.
     *
     * @param id business settings identifier
     * @param deliveryFee configured delivery fee
     * @param hstRate configured tax rate
     */
    public BusinessSettings(
            Long id,
            BigDecimal deliveryFee,
            BigDecimal hstRate) {

        this.id = id;
        this.deliveryFee = deliveryFee;
        this.hstRate = hstRate;
    }
}
