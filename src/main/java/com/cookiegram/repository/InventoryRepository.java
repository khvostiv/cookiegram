package com.cookiegram.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.cookiegram.model.InventoryItem;
import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Provides database access for Cookiegram inventory items.
 *
 * Supports inventory retrieval, category filtering,
 * duplicate checking, and archived item exclusion.
 *
 * @author Harleen Kaur
 */
@Repository
public interface InventoryRepository
        extends JpaRepository<InventoryItem, Long> {

    /**
     * Retrieves all non-archived inventory items.
     *
     * @return list of active inventory items
     */
    List<InventoryItem> findByArchivedFalse();

    /**
     * Finds an active inventory item by its identifier.
     *
     * @param id the inventory item identifier
     * @return the matching inventory item
     */
    Optional<InventoryItem> findByIdAndArchivedFalse(Long id);

    /**
     * Finds an inventory item by its name.
     *
     * @param name the inventory item name
     * @return the matching non-archived inventory item
     */
    Optional<InventoryItem>
        findByNameIgnoreCaseAndArchivedFalse(String name);

    /**
     * Retrieves inventory items belonging to a category.
     *
     * @param category the inventory category
     * @return matching non-archived inventory items
     */
    List<InventoryItem>
        findByCategoryIgnoreCaseAndArchivedFalse(String category);
    
    /**
     * Retrieves and locks an inventory item for a stock update.
     *
     * Must be called within an active database transaction.
     * Prevents simultaneous reservation requests from allocating
     * the same available inventory.
     *
     * @param id the inventory item identifier
     * @return the locked inventory item, if found
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM InventoryItem i WHERE i.id = :id")
    Optional<InventoryItem> findByIdForUpdate(
            @Param("id") Long id);
}
