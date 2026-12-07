package com.cookiegram.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import java.time.Instant;

@Entity
@Table(name = "customer_reviews")
@Getter
@Setter
@NoArgsConstructor
public class CustomerReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long orderId;

    @Column
    private Long customerId;

    @Column(nullable = false, length = 100)
    private String displayName;

    @Column(nullable = false, length = 255)
    private String productName;

    @Column(nullable = false)
    private int rating;

    @Column(nullable = false, length = 2000)
    private String comments;

    @Lob
    private String photoData;

    @Column(length = 2000)
    private String businessReply;

    private boolean hidden;

    @Column(nullable = false)
    private boolean withdrawn = false;

    @Column(length = 500)
    private String moderationReason;

    @Column(nullable = false, length = 40)
    private String issueStatus = "None";

    @Column(length = 100)
    private String issueCategory;

    @Column(length = 20)
    private String priority;

    @Column(length = 4000)
    private String internalNotes;

    @Column(length = 2000)
    private String resolution;

    private Instant resolvedAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Version
    private Long version;
}