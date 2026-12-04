package com.cookiegram.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.cookiegram.model.Promotion;
import com.cookiegram.service.PromotionService;
import com.cookiegram.service.PromotionService.PriceDetails;

/**
 * Handles owner-side promotion and flash sale management.
 *
 * Provides APIs for creating, editing, activating,
 * deactivating, removing, and previewing promotions.
 *
 */
@RestController
@RequestMapping("/owner/api/promotions")
public class PromotionController {

    private final PromotionService promotionService;

    /**
     * Constructs the promotion controller.
     *
     * @param promotionService promotion business logic service
     */
    public PromotionController(
            PromotionService promotionService) {

        this.promotionService = promotionService;
    }

    /**
     * Represents a promotion activation request.
     *
     * @param active requested activation status
     */
    public record ActivationRequest(Boolean active) {
    }

    /**
     * Retrieves all non-archived promotions.
     *
     * @return list of promotions
     */
    @GetMapping
    public List<Promotion> getAllPromotions() {

        return promotionService.getAllPromotions();
    }

    /**
     * Retrieves a particular promotion.
     *
     * @param id promotion identifier
     * @return requested promotion
     */
    @GetMapping("/{id}")
    public Promotion getPromotion(
            @PathVariable Long id) {

        return promotionService.getPromotionById(id);
    }

    /**
     * Creates a new promotion.
     *
     * @param promotion submitted promotion information
     * @return newly created promotion
     */
    @PostMapping
    public ResponseEntity<Promotion> addPromotion(
            @RequestBody Promotion promotion) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(promotionService.addPromotion(promotion));
    }

    /**
     * Updates an existing promotion.
     *
     * @param id promotion identifier
     * @param promotion updated promotion information
     * @return updated promotion
     */
    @PutMapping("/{id}")
    public Promotion updatePromotion(
            @PathVariable Long id,
            @RequestBody Promotion promotion) {

        return promotionService.updatePromotion(
                id, promotion);
    }

    /**
     * Activates or deactivates a promotion.
     *
     * @param id promotion identifier
     * @param request requested activation status
     * @return updated promotion
     */
    @PatchMapping("/{id}/activation")
    public Promotion updateActivation(
            @PathVariable Long id,
            @RequestBody ActivationRequest request) {

        if (request.active() == null) {

            throw new IllegalArgumentException(
                    "Activation status is required.");
        }

        return promotionService.updateActivation(
                id, request.active());
    }

    /**
     * Archives a promotion.
     *
     * @param id promotion identifier
     * @return confirmation of successful removal
     */
    @DeleteMapping("/{id}")
    public Map<String, String> removePromotion(
            @PathVariable Long id) {

        promotionService.removePromotion(id);

        return Map.of(
                "message", "Promotion removed successfully.");
    }

    /**
     * Retrieves currently valid promotions.
     *
     * @return list of current promotions
     */
    @GetMapping("/current")
    public List<Promotion> getCurrentPromotions() {

        return promotionService.getCurrentPromotions();
    }

    /**
     * Previews the best promotional price for a product.
     *
     * @param productId product identifier
     * @return promotional pricing details
     */
    @GetMapping("/price/{productId}")
    public PriceDetails previewPrice(
            @PathVariable Long productId) {

        return promotionService
                .calculatePromotionalPrice(productId);
    }

    /**
     * Handles invalid promotion management requests.
     *
     * @param exception validation exception
     * @return HTTP 400 validation error response
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>>
            handleValidationError(
                    IllegalArgumentException exception) {

        return ResponseEntity.badRequest().body(
                Map.of("message", exception.getMessage()));
    }
}
