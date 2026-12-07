package com.cookiegram.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import com.cookiegram.model.Product;
import com.cookiegram.service.ProductService;
import org.springframework.security.web.csrf.CsrfToken;

/**
 * Handles owner-side product management requests.
 *
 * Provides page navigation and backend endpoints for product creation,
 * retrieval, modification, removal, and availability management.
 *
 */
@Controller
@RequestMapping("/owner")
public class ProductController {

	private final ProductService productService;

	/**
	 * Constructs the product controller.
	 *
	 * @param productService service for product business logic
	 */
	public ProductController(ProductService productService) {
		this.productService = productService;
	}

	/**
	 * Opens the existing Product Management page.
	 *
	 * @return Product Management template
	 */
	@GetMapping("/products")
	public String productManagement() {
		return "owner-products";
	}

	/**
	 * Opens the existing Product Availability page.
	 *
	 * @return Product Availability template
	 */
	@GetMapping("/product-availability")
	public String productAvailability() {
		return "owner-product-availability";
	}

	/**
	 * Retrieves all non-archived products.
	 *
	 * @return list of catalogue products
	 */
	@GetMapping("/api/products")
	@ResponseBody
	public List<Product> getProducts() {
		return productService.getAllProducts();
	}

	/**
	 * Retrieves an individual product.
	 *
	 * @param id the product identifier
	 * @return the requested product
	 */
	@GetMapping("/api/products/{id}")
	@ResponseBody
	public Product getProduct(@PathVariable Long id) {
		return productService.getProductById(id);
	}

	/**
	 * Creates a new product.
	 *
	 * @param product submitted product information
	 * @return the newly created product
	 */
	@PostMapping("/api/products")
	@ResponseBody
	public ResponseEntity<Product> addProduct(@RequestBody Product product) {

		Product savedProduct = productService.addProduct(product);

		return ResponseEntity.status(HttpStatus.CREATED).body(savedProduct);
	}

	/**
	 * Updates an existing product.
	 *
	 * @param id      the product identifier
	 * @param product updated product information
	 * @return the updated product
	 */
	@PutMapping("/api/products/{id}")
	@ResponseBody
	public Product updateProduct(@PathVariable Long id, @RequestBody Product product) {

		return productService.updateProduct(id, product);
	}

	/**
	 * Archives an existing product.
	 *
	 * @param id the product identifier
	 * @return confirmation of successful removal
	 */
	@DeleteMapping("/api/products/{id}")
	@ResponseBody
	public ResponseEntity<Map<String, String>> removeProduct(@PathVariable Long id) {

		productService.removeProduct(id);

		return ResponseEntity.ok(Map.of("message", "Product removed successfully."));
	}

	/**
	 * Represents a manual product availability update.
	 *
	 * @param available requested availability status
	 * @param reason optional reason for the update
	 */
	public record AvailabilityRequest(
	        Boolean available,
	        String reason) {
	}

	/**
	 * Updates manual product availability after inventory validation.
	 *
	 * @param id product identifier
	 * @param request requested availability and optional reason
	 * @return updated product
	 */
	@PatchMapping("/api/products/{id}/availability")
	@ResponseBody
	public Product updateAvailability(
	        @PathVariable Long id,
	        @RequestBody AvailabilityRequest request) {

	    if (request.available() == null) {

	        throw new IllegalArgumentException(
	                "Availability status is required.");
	    }

	    return productService.updateAvailability(
	            id,
	            request.available(),
	            request.reason());
	}

	/**
	 * Handles invalid product management requests.
	 *
	 * @param exception the validation exception
	 * @return an appropriate error response
	 */
	@ExceptionHandler(IllegalArgumentException.class)
	@ResponseBody
	public ResponseEntity<Map<String, String>> handleValidationError(IllegalArgumentException exception) {

		return ResponseEntity.badRequest().body(Map.of("message", exception.getMessage()));
	}

	/**
	 * Retrieves the current CSRF token for secure API requests.
	 *
	 * @param csrfToken the current Spring Security CSRF token
	 * @return CSRF token and associated header name
	 */
	@GetMapping("/api/csrf")
	@ResponseBody
	public Map<String, String> getCsrfToken(CsrfToken csrfToken) {

		return Map.of("token", csrfToken.getToken(), "headerName", csrfToken.getHeaderName());
	}

	/**
	 * Searches the owner catalogue using optional filters without returning
	 * archived records.
	 */
	@GetMapping("/api/products/search")
	@ResponseBody
	public List<Product> searchProducts(@RequestParam(required = false) String search,
			@RequestParam(required = false) String category, @RequestParam(required = false) Boolean available,
			@RequestParam(required = false) String sort) {
		var comparator = switch (sort == null ? "name" : sort) {
		case "priceAsc" -> java.util.Comparator.comparing(Product::getPrice);
		case "priceDesc" -> java.util.Comparator.comparing(Product::getPrice).reversed();
		case "nameDesc" -> java.util.Comparator.comparing(Product::getName, String.CASE_INSENSITIVE_ORDER).reversed();
		default -> java.util.Comparator.comparing(Product::getName, String.CASE_INSENSITIVE_ORDER);
		};
		return productService.getAllProducts().stream()
				.filter(p -> search == null || search.isBlank()
						|| p.getName().toLowerCase(java.util.Locale.ROOT)
								.contains(search.trim().toLowerCase(java.util.Locale.ROOT)))
				.filter(p -> category == null || category.isBlank() || category.equalsIgnoreCase(p.getCategory()))
				.filter(p -> available == null || available == p.isAvailable()).sorted(comparator).toList();
	}
	
	/**
	 * Retrieves product availability and inventory restriction counts.
	 *
	 * @return current product availability summary
	 */
	@GetMapping("/api/products/availability-summary")
	@ResponseBody
	public ProductService.AvailabilitySummary
	        getAvailabilitySummary() {

	    return productService.getAvailabilitySummary();
	}

}
