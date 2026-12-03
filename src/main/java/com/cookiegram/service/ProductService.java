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
 * @author Harleen Kaur
 */
@Service
public class ProductService {

    private final ProductRepository productRepository;

    /**
     * Constructs the product service.
     *
     * @param productRepository repository for product records
     */
    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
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
     * Updates the manual availability status of a product.
     *
     * Inventory validation will be integrated through
     * Inventory Management.
     *
     * @param id the product identifier
     * @param available the requested availability status
     * @return the updated product
     */
    @Transactional
    public Product updateAvailability(Long id, boolean available) {

        Product product = getProductById(id);

        product.setAvailable(available);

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
}
