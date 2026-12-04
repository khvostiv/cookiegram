package com.cookiegram.model;

import java.time.DayOfWeek;
import java.time.LocalTime;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents regular weekly operating hours
 * configured by the Cookiegram owner.
 *
 */
@Entity
@Table(name = "business_hours")
@Data
@NoArgsConstructor
public class BusinessHours {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, unique = true)
    private DayOfWeek dayOfWeek;

    private LocalTime openingTime;

    private LocalTime closingTime;

    @Column(nullable = false)
    private boolean closed = true;

    /**
     * Constructs a weekly business hours record.
     *
     * @param dayOfWeek the day of the week
     * @param openingTime business opening time
     * @param closingTime business closing time
     * @param closed whether the business is closed
     */
    public BusinessHours(
            DayOfWeek dayOfWeek,
            LocalTime openingTime,
            LocalTime closingTime,
            boolean closed) {

        this.dayOfWeek = dayOfWeek;
        this.openingTime = openingTime;
        this.closingTime = closingTime;
        this.closed = closed;
    }
}
