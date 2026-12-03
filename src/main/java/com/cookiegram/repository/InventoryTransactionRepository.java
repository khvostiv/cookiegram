package com.cookiegram.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.cookiegram.model.InventoryTransaction;

/**
 * Provides database access for historical inventory
 * transaction records.
 *
 */
@Repository
public interface InventoryTransactionRepository
        extends JpaRepository<InventoryTransaction, Long> {

    /**
     * Retrieves inventory transactions in reverse
     * chronological order.
     *
     * @return list of inventory transaction records
     */
    List<InventoryTransaction>
        findAllByOrderByCreatedAtDesc();

    /**
     * Retrieves transaction history for a particular
     * inventory item.
     *
     * @param inventoryItemId inventory item identifier
     * @return transaction history for the inventory item
     */
    List<InventoryTransaction>
        findByInventoryItemIdOrderByCreatedAtDesc(
                Long inventoryItemId);
}
