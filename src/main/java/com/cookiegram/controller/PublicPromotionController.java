package com.cookiegram.controller;

import java.util.List;

import org.springframework.web.bind.annotation.*;

import com.cookiegram.model.Promotion;
import com.cookiegram.service.PromotionService;
import com.cookiegram.service.PromotionService.PriceDetails;

/**
 * Provides public access to current Cookiegram promotions
 * and promotional product prices.
 *
 */
@RestController
@RequestMapping("/api/promotions")
public class PublicPromotionController {

    private final PromotionService promotionService;

    /**
     * Constructs the public promotion controller.
     *
     * @param promotionService promotion business logic service
     */
    public PublicPromotionController(
            PromotionService promotionService) {

        this.promotionService = promotionService;
    }

    /**
     * Retrieves currently valid customer promotions.
     *
     * @return active and unexpired promotions
     */
    @GetMapping
    public List<Promotion> getPromotions() {

        return promotionService.getCurrentPromotions();
    }

    /**
     * Retrieves the promotional price for a product.
     *
     * @param productId product identifier
     * @return promotional pricing information
     */
    @GetMapping("/price/{productId}")
    public PriceDetails getPromotionalPrice(
            @PathVariable Long productId) {

        return promotionService
                .calculatePromotionalPrice(productId);
    }
}
