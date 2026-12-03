package com.cookiegram.controller;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.cookiegram.service.ProductIngredientService;
import com.cookiegram.service.ProductIngredientService.IngredientDetails;

/**
 * Handles owner-side product inventory requirement requests.
 *
 * Allows the owner to manage product ingredients and
 * packaging requirements, check inventory availability,
 * and determine whether a product can be ordered.
 *
 */
@RestController
@RequestMapping("/owner/api/products")
public class ProductIngredientController {

    private final ProductIngredientService ingredientService;

    /**
     * Constructs the product ingredient controller.
     *
     * @param ingredientService service for managing product
     *        inventory requirements
     */
    public ProductIngredientController(
            ProductIngredientService ingredientService) {

        this.ingredientService = ingredientService;
    }

    /**
     * Represents a request to assign or update an ingredient.
     *
     * @param inventoryItemId inventory item identifier
     * @param quantityRequired quantity required per product
     */
    public record IngredientRequest(
            Long inventoryItemId,
            BigDecimal quantityRequired) {
    }

    /**
     * Retrieves all inventory requirements for a product.
     *
     * @param productId product identifier
     * @return list of product ingredient details
     */
    @GetMapping("/{productId}/ingredients")
    public List<IngredientDetails> getIngredients(
            @PathVariable Long productId) {

        return ingredientService.getIngredients(productId);
    }

    /**
     * Assigns an inventory item to a product or updates
     * its required quantity.
     *
     * @param productId product identifier
     * @param request inventory requirement information
     * @return saved ingredient details
     */
    @PostMapping("/{productId}/ingredients")
    public IngredientDetails saveIngredient(
            @PathVariable Long productId,
            @RequestBody IngredientRequest request) {

        return ingredientService.saveIngredient(
                productId,
                request.inventoryItemId(),
                request.quantityRequired());
    }

    /**
     * Removes an inventory requirement from a product.
     *
     * @param productId product identifier
     * @param inventoryItemId inventory item identifier
     * @return confirmation of successful removal
     */
    @DeleteMapping(
            "/{productId}/ingredients/{inventoryItemId}")
    public ResponseEntity<Map<String, String>> removeIngredient(
            @PathVariable Long productId,
            @PathVariable Long inventoryItemId) {

        ingredientService.removeIngredient(
                productId, inventoryItemId);

        return ResponseEntity.ok(Map.of(
                "message",
                "Product ingredient removed successfully."));
    }

    /**
     * Checks inventory availability and effective product
     * availability for a requested quantity.
     *
     * @param productId product identifier
     * @param quantity requested product quantity
     * @return inventory and product availability information
     */
    @GetMapping("/{productId}/stock-status")
    public Map<String, Object> getStockStatus(
            @PathVariable Long productId,
            @RequestParam(defaultValue = "1") int quantity) {

        boolean sufficientStock =
                ingredientService.hasSufficientStock(
                        productId, quantity);

        boolean orderable =
                ingredientService.isProductOrderable(
                        productId, quantity);

        return Map.of(
                "productId", productId,
                "requestedQuantity", quantity,
                "sufficientStock", sufficientStock,
                "orderable", orderable);
    }

    /**
     * Handles invalid product ingredient requests.
     *
     * @param exception validation exception
     * @return error response describing the validation failure
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>>
            handleValidationError(
                    IllegalArgumentException exception) {

        return ResponseEntity.badRequest().body(
                Map.of("message", exception.getMessage()));
    }
}
