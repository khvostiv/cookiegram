package com.cookiegram.repository;

import java.time.DayOfWeek;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.cookiegram.model.BusinessHours;

/**
 * Provides database access for weekly business hours.
 *
 */
@Repository
public interface BusinessHoursRepository
        extends JpaRepository<BusinessHours, Long> {

    /**
     * Retrieves business hours for a specific day.
     *
     * @param dayOfWeek the requested day
     * @return matching business hours, if configured
     */
    Optional<BusinessHours> findByDayOfWeek(
            DayOfWeek dayOfWeek);
}
