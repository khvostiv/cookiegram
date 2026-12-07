package com.cookiegram.controller;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cookiegram.service.ProductService;
import com.cookiegram.service.ProductIngredientService;
import com.cookiegram.service.CustomerSupportService;
import com.cookiegram.service.PromotionService;

@RestController
public class PublicProductController {

    private final ProductService productService;
    private final ProductIngredientService ingredientService;
    private final CustomerSupportService customerSupportService;
    private final PromotionService promotionService;

    public PublicProductController(
            ProductService productService,
            ProductIngredientService ingredientService,
            CustomerSupportService customerSupportService,
            PromotionService promotionService) {

        this.productService = productService;
        this.ingredientService = ingredientService;
        this.customerSupportService = customerSupportService;
        this.promotionService = promotionService;
    }

    public record PublicProduct(
            Long id,
            String name,
            String description,
            String category,
            BigDecimal price,
            String imageUrl,
            String altText,
            boolean available,
            Double averageRating,
            BigDecimal originalPrice,
            BigDecimal discountAmount,
            Long promotionId,
            String promotionName) {
    }

    @GetMapping("/customer/api/products")
    public List<PublicProduct> getProducts(
            @RequestParam(
                name = "availableOnly",
                defaultValue = "false"
            ) boolean availableOnly) {

        var reviews = customerSupportService.publicReviews();

        return productService.getAllProducts()
                .stream()
                .map(product -> {

                    boolean available =
                            ingredientService.isProductOrderable(
                                    product.getId(), 1);

                    Double averageRating = reviews.stream()
                            .filter(review ->
                                    product.getName().equalsIgnoreCase(
                                            review.productName()))
                            .mapToInt(review -> review.rating())
                            .average()
                            .stream()
                            .boxed()
                            .findFirst()
                            .orElse(null);

                    PromotionService.PriceDetails pricing =
                            promotionService.calculatePromotionalPrice(
                                    product.getId());

                    return new PublicProduct(
                            product.getId(),
                            product.getName(),
                            product.getDescription(),
                            product.getCategory(),
                            pricing.finalPrice(),
                            product.getPhotoUrl(),
                            product.getAltText(),
                            available,
                            averageRating,
                            pricing.originalPrice(),
                            pricing.discountAmount(),
                            pricing.promotionId(),
                            pricing.promotionName()
                    );
                })
                .filter(product ->
                        !availableOnly || product.available())
                .toList();
    }
}