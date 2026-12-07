package com.cookiegram.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import java.time.Instant;

@Entity
@Table(name = "bulk_order_requests")
@Getter
@Setter
@NoArgsConstructor
public class BulkOrderRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = true)
    private Long customerId;

    @Column(length = 60)
    private String guestFirstName;

    @Column(length = 60)
    private String guestLastName;

    @Column(length = 254)
    private String guestEmail;

    @Column(length = 30)
    private String guestPhone;

    @Column(length = 64, unique = true)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String guestTrackingTokenHash;

    @Column(nullable = false)
    private Long productId;

    private int quantity;

    @Column(nullable = false, length = 150)
    private String occasion;

    @Column(nullable = false, length = 4000)
    private String requirements;

    @Column(nullable = false)
    private java.time.LocalDate requiredDate;

    @Column(nullable = false, length = 10)
    private String requiredTime;

    @Column(nullable = false, length = 30)
    private String orderMethod;

    @Column(nullable = false, length = 30)
    private String status = "Pending";

    @Column(length = 2000)
    private String ownerNotes;

    private Long linkedOrderId;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Version
    private Long version;
}