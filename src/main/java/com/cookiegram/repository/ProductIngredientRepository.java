package com.cookiegram.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.cookiegram.model.ProductIngredient;

/**
 * Provides database access for product inventory requirements.
 *
 */
@Repository
public interface ProductIngredientRepository
        extends JpaRepository<ProductIngredient, Long> {

    /**
     * Retrieves all inventory requirements for a product.
     *
     * @param productId the product identifier
     * @return list of inventory requirements
     */
    List<ProductIngredient> findByProductId(Long productId);

    /**
     * Retrieves products associated with an inventory item.
     *
     * @param inventoryItemId the inventory item identifier
     * @return list of associated product requirements
     */
    List<ProductIngredient> findByInventoryItemId(
            Long inventoryItemId);

    /**
     * Finds a specific product inventory requirement.
     *
     * @param productId the product identifier
     * @param inventoryItemId the inventory item identifier
     * @return the matching product inventory requirement
     */
    Optional<ProductIngredient>
        findByProductIdAndInventoryItemId(
            Long productId, Long inventoryItemId);

    /**
     * Checks whether an active product depends on an
     * inventory item.
     *
     * @param inventoryItemId the inventory item identifier
     * @return true if an active product uses the inventory item
     */
    boolean existsByInventoryItemIdAndProductArchivedFalse(
            Long inventoryItemId);
}
