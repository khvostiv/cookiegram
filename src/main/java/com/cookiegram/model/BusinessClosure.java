package com.cookiegram.model;

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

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

    private LocalTime startTime;

    private LocalTime endTime;

    @Column(length = 100)
    private String closureType;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(length = 1000)
    private String customerMessage;

    @Column(nullable = false)
    private boolean active = true;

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