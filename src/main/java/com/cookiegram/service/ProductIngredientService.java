package com.cookiegram.service;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cookiegram.model.Product;
import com.cookiegram.model.InventoryItem;
import com.cookiegram.model.ProductIngredient;
import com.cookiegram.repository.ProductRepository;
import com.cookiegram.repository.InventoryRepository;
import com.cookiegram.repository.ProductIngredientRepository;

/**
 * Manages inventory requirements for Cookiegram products.
 *
 * Supports ingredient assignment, quantity updates,
 * ingredient removal, and stock-based availability checks.
 *
 */
@Service
public class ProductIngredientService {

    private final ProductIngredientRepository ingredientRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;

    /**
     * Constructs the product ingredient service.
     *
     * @param ingredientRepository product ingredient repository
     * @param productRepository product repository
     * @param inventoryRepository inventory repository
     */
    public ProductIngredientService(
            ProductIngredientRepository ingredientRepository,
            ProductRepository productRepository,
            InventoryRepository inventoryRepository) {

        this.ingredientRepository = ingredientRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
    }

    /**
     * Represents an inventory requirement returned to the client.
     *
     * @param id requirement identifier
     * @param inventoryItemId inventory item identifier
     * @param name inventory item name
     * @param unit inventory measurement unit
     * @param quantityRequired quantity required per product
     * @param currentQuantity current inventory quantity
     * @param sufficientStock whether sufficient stock is available
     */
    public record IngredientDetails(
            Long id,
            Long inventoryItemId,
            String name,
            String unit,
            BigDecimal quantityRequired,
            BigDecimal currentQuantity,
            boolean sufficientStock) {
    }

    /**
     * Retrieves inventory requirements for a product.
     *
     * @param productId product identifier
     * @return list of inventory requirement details
     */
    @Transactional(readOnly = true)
    public List<IngredientDetails> getIngredients(Long productId) {

        getProduct(productId);

        return ingredientRepository.findByProductId(productId)
                .stream()
                .map(this::toDetails)
                .toList();
    }

    /**
     * Assigns an inventory item to a product or updates an
     * existing inventory requirement.
     *
     * @param productId product identifier
     * @param inventoryItemId inventory item identifier
     * @param quantityRequired quantity required per product
     * @return saved inventory requirement details
     * @throws IllegalArgumentException if the product,
     *         inventory item, or quantity is invalid
     */
    @Transactional
    public IngredientDetails saveIngredient(
            Long productId,
            Long inventoryItemId,
            BigDecimal quantityRequired) {

        validateRequiredQuantity(quantityRequired);

        Product product = getProduct(productId);

        if (inventoryItemId == null) {
            throw new IllegalArgumentException(
                    "Inventory item identifier is required.");
        }

        InventoryItem inventoryItem = inventoryRepository
                .findByIdAndArchivedFalse(inventoryItemId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Inventory item not found."));

        ProductIngredient ingredient = ingredientRepository
                .findByProductIdAndInventoryItemId(
                        productId, inventoryItemId)
                .orElseGet(() -> new ProductIngredient(
                        product, inventoryItem, quantityRequired));

        ingredient.setQuantityRequired(quantityRequired);

        return toDetails(ingredientRepository.save(ingredient));
    }

    /**
     * Removes an inventory requirement from a product.
     *
     * @param productId product identifier
     * @param inventoryItemId inventory item identifier
     * @throws IllegalArgumentException if the requirement
     *         does not exist
     */
    @Transactional
    public void removeIngredient(
            Long productId, Long inventoryItemId) {

        getProduct(productId);

        ProductIngredient ingredient = ingredientRepository
                .findByProductIdAndInventoryItemId(
                        productId, inventoryItemId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Product ingredient not found."));

        ingredientRepository.delete(ingredient);
    }

    /**
     * Determines whether sufficient inventory exists
     * to prepare the requested number of products.
     *
     * @param productId product identifier
     * @param quantity requested product quantity
     * @return true if all inventory requirements are satisfied
     * @throws IllegalArgumentException if quantity is invalid
     */
    @Transactional(readOnly = true)
    public boolean hasSufficientStock(
            Long productId, int quantity) {

        if (quantity <= 0) {
            throw new IllegalArgumentException(
                    "Product quantity must be greater than zero.");
        }

        getProduct(productId);

        List<ProductIngredient> ingredients =
                ingredientRepository.findByProductId(productId);

        for (ProductIngredient ingredient : ingredients) {

            InventoryItem item = ingredient.getInventoryItem();

            BigDecimal required = ingredient.getQuantityRequired()
                    .multiply(BigDecimal.valueOf(quantity));

            if (item.isArchived()
                    || !item.isAvailable()
                    || item.getQuantity().compareTo(required) < 0) {

                return false;
            }
        }

        return true;
    }

    /**
     * Determines whether a product can currently be ordered.
     *
     * Manual availability and inventory availability
     * are evaluated independently.
     *
     * @param productId product identifier
     * @param quantity requested product quantity
     * @return true if manually enabled and sufficiently stocked
     */
    @Transactional(readOnly = true)
    public boolean isProductOrderable(
            Long productId, int quantity) {

        Product product = getProduct(productId);

        return product.isAvailable()
                && hasSufficientStock(productId, quantity);
    }

    /**
     * Retrieves a non-archived product.
     *
     * @param productId product identifier
     * @return matching product
     * @throws IllegalArgumentException if product is not found
     */
    private Product getProduct(Long productId) {

        return productRepository
                .findByIdAndArchivedFalse(productId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Product not found."));
    }

    /**
     * Converts an inventory requirement into response details.
     *
     * @param ingredient product inventory requirement
     * @return ingredient response details
     */
    private IngredientDetails toDetails(
            ProductIngredient ingredient) {

        InventoryItem item = ingredient.getInventoryItem();

        boolean sufficient = !item.isArchived()
                && item.isAvailable()
                && item.getQuantity().compareTo(
                        ingredient.getQuantityRequired()) >= 0;

        return new IngredientDetails(
                ingredient.getId(),
                item.getId(),
                item.getName(),
                item.getUnit(),
                ingredient.getQuantityRequired(),
                item.getQuantity(),
                sufficient);
    }

    /**
     * Validates the required inventory quantity.
     *
     * @param quantity required inventory quantity
     * @throws IllegalArgumentException if quantity is invalid
     */
    private void validateRequiredQuantity(
            BigDecimal quantity) {

        if (quantity == null
                || quantity.compareTo(BigDecimal.ZERO) <= 0) {

            throw new IllegalArgumentException(
                    "Required quantity must be greater than zero.");
        }

        if (quantity.stripTrailingZeros().scale() > 3
                || quantity.compareTo(
                        new BigDecimal("999999999.999")) > 0) {

            throw new IllegalArgumentException(
                    "Required quantity exceeds supported precision.");
        }
    }
}
