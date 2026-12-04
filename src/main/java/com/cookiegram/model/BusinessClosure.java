package com.cookiegram.model;

import java.time.LocalDate;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a scheduled or temporary business closure.
 *
 * Supports holidays, vacations, emergencies,
 * and other temporary business closures.
 *
 */
@Entity
@Table(name = "business_closures")
@Data
@NoArgsConstructor
public class BusinessClosure {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private LocalDate endDate;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(length = 1000)
    private String customerMessage;

    @Column(nullable = false)
    private boolean active = true;

    /**
     * Constructs a scheduled business closure.
     *
     * @param startDate first closure date
     * @param endDate final closure date
     * @param reason reason for the closure
     * @param customerMessage message displayed to customers
     */
    public BusinessClosure(
            LocalDate startDate,
            LocalDate endDate,
            String reason,
            String customerMessage) {

        this.startDate = startDate;
        this.endDate = endDate;
        this.reason = reason;
        this.customerMessage = customerMessage;
        this.active = true;
    }
}
