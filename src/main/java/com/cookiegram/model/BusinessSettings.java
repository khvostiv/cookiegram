package com.cookiegram.model;

import java.math.BigDecimal;
import java.time.LocalTime;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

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
            columnDefinition = "varchar(255) default 'America/Toronto'")
    private String timeZone = "America/Toronto";

    @Column(nullable = false,
            columnDefinition = "boolean default true")
    private boolean pickupEnabled = true;

    @Column(nullable = false,
            columnDefinition = "boolean default true")
    private boolean deliveryEnabled = true;

    @Column(nullable = false,
            columnDefinition = "boolean default true")
    private boolean bulkOrdersEnabled = true;

    @Column(nullable = false,
            columnDefinition = "integer default 13")
    private int bulkMinimumQuantity = 13;

    @Column(nullable = false,
            columnDefinition = "integer default 1000")
    private int bulkMaximumQuantity = 1000;

    @Column(nullable = false,
            columnDefinition = "integer default 24")
    private int bulkAdvanceNoticeHours = 24;

    @Column(nullable = false,
            columnDefinition = "boolean default true")
    private boolean bulkPickupEnabled = true;

    @Column(nullable = false,
            columnDefinition = "boolean default true")
    private boolean bulkDeliveryEnabled = true;

    @Column(columnDefinition = "time default '09:00:00'")
    private LocalTime pickupStartTime = LocalTime.of(9, 0);

    @Column(columnDefinition = "time default '18:00:00'")
    private LocalTime pickupEndTime = LocalTime.of(18, 0);

    @Column(columnDefinition = "time default '09:00:00'")
    private LocalTime deliveryStartTime = LocalTime.of(9, 0);

    @Column(columnDefinition = "time default '18:00:00'")
    private LocalTime deliveryEndTime = LocalTime.of(18, 0);

    @Column(nullable = false,
            columnDefinition = "integer default 30")
    private int pickupSlotMinutes = 30;

    @Column(nullable = false,
            columnDefinition = "integer default 30")
    private int deliverySlotMinutes = 30;

    @Column(nullable = false,
            columnDefinition = "integer default 120")
    private int preparationMinutes = 120;

    @Column(length = 1000)
    private String deliveryInstructions;

    private String email;

    private String phone;

    @Column(length = 1000)
    private String address;

    private String street;

    @Column(length = 50)
    private String unit;

    @Column(length = 100)
    private String city;

    @Column(length = 100)
    private String province;

    @Column(length = 7)
    private String postalCode;

    @Column(length = 100)
    private String country = "Canada";

    private String mapUrl;

    @Column(length = 500)
    private String pickupInstructions;

    private String tiktokUrl;

    private String otherSocialUrl;

    private String supportEmail;

    @Column(length = 50)
    private String supportPhone;

    @Column(length = 500)
    private String contactMessage;

    @Column(length = 5000)
    private String aboutBusiness;

    private String logoUrl;

    private String instagramUrl;

    private String facebookUrl;

    private String websiteUrl;

    @Column(nullable = false,
            columnDefinition = "boolean default true")
    private boolean onlineCardEnabled = true;

    @Column(nullable = false,
            columnDefinition = "boolean default true")
    private boolean payAtPickupEnabled = true;

    @Column(length = 100)
    private String ownerName;

    @Column(length = 150)
    private String ownerTitle;

    @Column(length = 3000)
    private String ownerIntroduction;

    private String ownerPhotoUrl;

    @Column(length = 200)
    private String ownerAlt;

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

    public BusinessSettings(
            Long id,
            BigDecimal deliveryFee,
            BigDecimal hstRate) {

        this.id = id;
        this.deliveryFee = deliveryFee;
        this.hstRate = hstRate;
    }
}