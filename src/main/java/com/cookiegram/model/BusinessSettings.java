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
     * Indicates whether new online card payments are accepted.
     */
    @Column(nullable = false,
            columnDefinition = "boolean default true")
    private boolean onlineCardEnabled = true;

    /**
     * Indicates whether customers can pay at pickup.
     */
    @Column(nullable = false,
            columnDefinition = "boolean default true")
    private boolean payAtPickupEnabled = true;
    
 // Public owner introduction

    @Column(length = 100)
    private String ownerName;

    @Column(length = 150)
    private String ownerTitle;

    @Column(length = 3000)
    private String ownerIntroduction;

    private String ownerPhotoUrl;

    @Column(length = 200)
    private String ownerAlt;


    // Public business story

    @Column(length = 150)
    private String aboutHeading;

    @Column(length = 3000)
    private String businessHistory;

    @Column(length = 4)
    private String establishedYear;

    @Column(length = 150)
    private String tagline;

    @Column(length = 2000)
    private String mission;

    @Column(length = 2000)
    private String vision;

    @Column(name = "values_text", length = 2000)
    private String values;

    @Column(length = 1000)
    private String customerMessage;

    private String businessPhotoUrl;

    @Column(length = 200)
    private String businessAlt;

    // Website branding

    @Column(length = 200)
    private String logoAlt;

    @Column(length = 7)
    private String primaryColour = "#f7df4f";

    @Column(length = 7)
    private String secondaryColour = "#c72f4d";

    @Column(length = 7)
    private String backgroundColour = "#eee5d1";

    @Column(length = 7)
    private String headingColour = "#38284d";

    @Column(length = 7)
    private String textColour = "#4a2c25";

    @Column(length = 7)
    private String accentColour = "#d9c8eb";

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
