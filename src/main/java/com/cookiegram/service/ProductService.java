package com.cookiegram.service;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cookiegram.model.Product;
import com.cookiegram.repository.ProductRepository;

/**
 * Provides business logic for Cookiegram product management.
 *
 * Supports product creation, retrieval, modification,
 * soft deletion, and manual availability management.
 *
 */
@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final ProductIngredientService productIngredientService;

    /**
     * Constructs the product service.
     *
     * @param productRepository repository for product records
     * @param productIngredientService inventory verification service
     */
    public ProductService(
            ProductRepository productRepository,
            ProductIngredientService productIngredientService) {

        this.productRepository = productRepository;
        this.productIngredientService = productIngredientService;
    }

    /**
     * Retrieves all non-archived products.
     *
     * @return list of active catalogue products
     */
    public List<Product> getAllProducts() {
        return productRepository.findByArchivedFalse();
    }

    /**
     * Retrieves a non-archived product by its identifier.
     *
     * @param id the product identifier
     * @return the requested product
     * @throws IllegalArgumentException if the product is not found
     */
    public Product getProductById(Long id) {
        return productRepository.findByIdAndArchivedFalse(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Product not found."));
    }

    /**
     * Creates and saves a new product.
     *
     * @param product the product information
     * @return the saved product
     * @throws IllegalArgumentException if information is invalid
     *         or a duplicate product exists
     */
    @Transactional
    public Product addProduct(Product product) {

        validateProduct(product);

        boolean duplicate = getAllProducts().stream()
                .anyMatch(existing -> existing.getName()
                        .equalsIgnoreCase(product.getName()));

        if (duplicate) {
            throw new IllegalArgumentException(
                    "A product with this name already exists.");
        }

        product.setId(null);
        product.setArchived(false);

        return productRepository.save(product);
    }

    /**
     * Updates an existing product's details.
     *
     * Availability is managed separately to prevent
     * unintended availability changes.
     *
     * @param id the product identifier
     * @param updatedProduct the updated product information
     * @return the saved product
     * @throws IllegalArgumentException if information is invalid
     *         or a duplicate product exists
     */
    @Transactional
    public Product updateProduct(Long id, Product updatedProduct) {

        Product existing = getProductById(id);

        validateProduct(updatedProduct);

        boolean duplicate = getAllProducts().stream()
                .anyMatch(product ->
                        !product.getId().equals(id)
                        && product.getName().equalsIgnoreCase(
                                updatedProduct.getName()));

        if (duplicate) {
            throw new IllegalArgumentException(
                    "A product with this name already exists.");
        }

        existing.setName(updatedProduct.getName());
        existing.setDescription(updatedProduct.getDescription());
        existing.setCategory(updatedProduct.getCategory());
        existing.setPrice(updatedProduct.getPrice());
        existing.setPhotoUrl(updatedProduct.getPhotoUrl());
        existing.setAltText(updatedProduct.getAltText());

        return productRepository.save(existing);
    }

    /**
     * Archives a product instead of permanently deleting it.
     *
     * Preserves historical records and prevents new ordering.
     *
     * @param id the product identifier
     * @throws IllegalArgumentException if the product is not found
     */
    @Transactional
    public void removeProduct(Long id) {

        Product product = getProductById(id);

        product.setArchived(true);
        product.setAvailable(false);

        productRepository.save(product);
    }

    /**
     * Updates manual product availability after validating
     * the required inventory.
     *
     * Restocking does not override manual unavailability.
     * Existing confirmed orders remain unchanged.
     *
     * @param id product identifier
     * @param available requested manual availability
     * @param reason optional reason for the availability change
     * @return updated product
     * @throws IllegalArgumentException if inventory is insufficient
     *         or the reason is invalid
     */
    @Transactional
    public Product updateAvailability(
            Long id, boolean available, String reason) {

        Product product = getProductById(id);

        if (reason != null && reason.trim().length() > 500) {
            throw new IllegalArgumentException(
                    "Availability reason cannot exceed 500 characters.");
        }

        if (available &&
                !productIngredientService.hasSufficientStock(id, 1)) {

            throw new IllegalArgumentException(
                    "Product cannot be activated because "
                    + "required inventory is insufficient.");
        }

        product.setAvailable(available);

        product.setAvailabilityReason(
                reason == null || reason.isBlank()
                        ? null : reason.trim());

        return productRepository.save(product);
    }

    /**
     * Validates required product information.
     *
     * @param product the product to validate
     * @throws IllegalArgumentException if product details are invalid
     */
    private void validateProduct(Product product) {

        if (product.getName() == null
                || product.getName().isBlank()) {
            throw new IllegalArgumentException(
                    "Product name is required.");
        }

        if (product.getDescription() == null
                || product.getDescription().isBlank()) {
            throw new IllegalArgumentException(
                    "Product description is required.");
        }

        if (product.getCategory() == null
                || product.getCategory().isBlank()) {
            throw new IllegalArgumentException(
                    "Product category is required.");
        }

        if (product.getPrice() == null
                || product.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Product price must be greater than zero.");
        }

        product.setName(product.getName().trim());
        product.setCategory(product.getCategory().trim());
        product.setDescription(product.getDescription().trim());

        if (product.getName().length() > 255
                || product.getCategory().length() > 255
                || product.getDescription().length() > 1000) {
            throw new IllegalArgumentException(
                    "Product information exceeds the allowed length.");
        }

        if (product.getPrice().scale() > 2
                || product.getPrice().compareTo(
                        new BigDecimal("99999999.99")) > 0) {
            throw new IllegalArgumentException(
                    "Invalid product price.");
        }
    }
    
    /**
     * Represents manual and inventory-based product availability.
     *
     * @param productId product identifier
     * @param name product name
     * @param manualAvailable owner's manual availability setting
     * @param sufficientStock whether required stock is available
     * @param inventoryRestricted whether inventory prevents ordering
     * @param orderable effective product availability
     * @param availabilityReason latest manual availability reason
     */
    public record ProductAvailabilityStatus(
            Long productId,
            String name,
            boolean manualAvailable,
            boolean sufficientStock,
            boolean inventoryRestricted,
            boolean orderable,
            String availabilityReason) {
    }

    /**
     * Represents product availability summary information.
     *
     * @param totalProducts total non-archived products
     * @param availableProducts effectively available products
     * @param unavailableProducts effectively unavailable products
     * @param inventoryRestrictedProducts products with insufficient stock
     * @param manuallyDisabledProducts manually disabled products
     * @param products individual product availability details
     */
    public record AvailabilitySummary(
            long totalProducts,
            long availableProducts,
            long unavailableProducts,
            long inventoryRestrictedProducts,
            long manuallyDisabledProducts,
            List<ProductAvailabilityStatus> products) {
    }

    /**
     * Retrieves current product availability and restriction counts.
     *
     * @return product availability summary
     */
    @Transactional(readOnly = true)
    public AvailabilitySummary getAvailabilitySummary() {

        List<ProductAvailabilityStatus> products =
                getAllProducts().stream()
                        .map(product -> {

                            boolean sufficientStock =
                                    productIngredientService
                                        .hasSufficientStock(
                                            product.getId(), 1);

                            return new ProductAvailabilityStatus(
                                    product.getId(),
                                    product.getName(),
                                    product.isAvailable(),
                                    sufficientStock,
                                    !sufficientStock,
                                    product.isAvailable()
                                        && sufficientStock,
                                    product.getAvailabilityReason());
                        })
                        .toList();

        long availableProducts = products.stream()
                .filter(ProductAvailabilityStatus::orderable)
                .count();

        long restrictedProducts = products.stream()
                .filter(ProductAvailabilityStatus::inventoryRestricted)
                .count();

        long manuallyDisabledProducts = products.stream()
                .filter(product -> !product.manualAvailable())
                .count();

        return new AvailabilitySummary(
                products.size(),
                availableProducts,
                products.size() - availableProducts,
                restrictedProducts,
                manuallyDisabledProducts,
                products);
    }
}
