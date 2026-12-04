package com.cookiegram.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.cookiegram.model.Promotion;

/**
 * Provides database access for Cookiegram promotions
 * and flash sales.
 *
 * Supports active promotion retrieval, duplicate
 * checking, and scheduled promotion filtering.
 *
 */
@Repository
public interface PromotionRepository
        extends JpaRepository<Promotion, Long> {

    /**
     * Retrieves all non-archived promotions.
     *
     * @return list of existing promotions
     */
    List<Promotion> findByArchivedFalseOrderByCreatedAtDesc();

    /**
     * Retrieves a non-archived promotion by identifier.
     *
     * @param id promotion identifier
     * @return matching promotion, if found
     */
    Optional<Promotion> findByIdAndArchivedFalse(Long id);

    /**
     * Finds a non-archived promotion by its name.
     *
     * @param name promotion name
     * @return matching promotion, if found
     */
    Optional<Promotion>
        findByNameIgnoreCaseAndArchivedFalse(String name);

    /**
     * Retrieves all currently valid and activated promotions.
     *
     * @param now current business date and time
     * @return promotions within their validity periods
     */
    @Query("""
        SELECT p FROM Promotion p
        WHERE p.active = true
        AND p.archived = false
        AND p.startDateTime <= :now
        AND p.endDateTime > :now
        ORDER BY p.endDateTime ASC
        """)
    List<Promotion> findCurrentPromotions(
            @Param("now") LocalDateTime now);
}
