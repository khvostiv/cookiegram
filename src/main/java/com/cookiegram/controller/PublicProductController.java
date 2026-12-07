package com.cookiegram.controller;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cookiegram.service.ProductService;
import com.cookiegram.service.ProductIngredientService;
import com.cookiegram.service.CustomerSupportService;

/**
 * Provides public access to the CookieGram product catalogue.
 *
 * Supports registered customers, guest customers,
 * product searching, filtering, and bulk order selection.
 *
 * Does not expose archived products or internal inventory records.
 *
 */
@RestController
public class PublicProductController {

    private final ProductService productService;
    private final ProductIngredientService ingredientService;
    private final CustomerSupportService customerSupportService;

    /**
     * Constructs the public product controller.
     *
     * @param productService product management service
     * @param ingredientService inventory verification service
     * @param customerSupportService customer review service
     */
    public PublicProductController(
            ProductService productService,
            ProductIngredientService ingredientService,
            CustomerSupportService customerSupportService) {

        this.productService = productService;
        this.ingredientService = ingredientService;
        this.customerSupportService = customerSupportService;
    }

    /**
     * Represents public product information.
     *
     * @param id product identifier
     * @param name product name
     * @param description product description
     * @param category product category
     * @param price configured product price
     * @param imageUrl product photo URL
     * @param altText image alternative text
     * @param available manual and inventory-based availability
     * @param averageRating average published customer rating
     */
    public record PublicProduct(
            Long id,
            String name,
            String description,
            String category,
            BigDecimal price,
            String imageUrl,
            String altText,
            boolean available,
            Double averageRating) {
    }

    /**
     * Retrieves non-archived products for customer browsing.
     *
     * Product availability is determined using both
     * manual availability and current inventory.
     *
     * Only published customer reviews contribute to ratings.
     *
     * @param availableOnly whether to return only available products
     * @return list of public product information
     */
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

                    return new PublicProduct(
                            product.getId(),
                            product.getName(),
                            product.getDescription(),
                            product.getCategory(),
                            product.getPrice(),
                            product.getPhotoUrl(),
                            product.getAltText(),
                            available,
                            averageRating
                    );
                })
                .filter(product ->
                        !availableOnly || product.available())
                .toList();
    }
}