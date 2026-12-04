package com.cookiegram.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.cookiegram.model.BusinessClosure;

/**
 * Provides database access for scheduled business closures.
 *
 */
@Repository
public interface BusinessClosureRepository
        extends JpaRepository<BusinessClosure, Long> {

    /**
     * Retrieves active closures in chronological order.
     *
     * @return list of active business closures
     */
    List<BusinessClosure>
        findByActiveTrueOrderByStartDateAsc();

    /**
     * Finds active closures covering a requested date.
     *
     * @param startDate latest permitted closure start date
     * @param endDate earliest permitted closure end date
     * @return matching business closures
     */
    List<BusinessClosure>
        findByActiveTrueAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                LocalDate startDate,
                LocalDate endDate);
}
