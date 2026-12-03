package com.cookiegram.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.cookiegram.model.Product;

/**
 * Repository for managing Cookiegram product records.
 *
 * Provides database operations for product retrieval,
 * searching, filtering, and availability management.
 *
 * Archived products are excluded from applicable queries
 * to preserve historical records.
 *
 * @author Harleen Kaur
 */
@Repository
public interface ProductRepository
        extends JpaRepository<Product, Long> {

    Optional<Product> findByNameIgnoreCase(String name);

    List<Product> findByArchivedFalse();

    List<Product> findByAvailableTrueAndArchivedFalse();

    List<Product> findByCategoryIgnoreCaseAndArchivedFalse(
            String category);

    List<Product> findByNameContainingIgnoreCaseAndArchivedFalse(
            String name);

    Optional<Product> findByIdAndArchivedFalse(Long id);
}
