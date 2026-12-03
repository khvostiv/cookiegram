package com.cookiegram.controller;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import com.cookiegram.model.InventoryItem;
import com.cookiegram.service.InventoryService;
import org.springframework.dao.OptimisticLockingFailureException;

import com.cookiegram.model.InventoryTransaction;

/**
 * Handles owner-side inventory management requests.
 *
 * Provides endpoints for inventory management, restocking, stock adjustments,
 * and stock alerts.
 *
 */
@Controller
@RequestMapping("/owner")
public class InventoryController {

	private final InventoryService inventoryService;

	/**
	 * Constructs the inventory controller.
	 *
	 * @param inventoryService service for inventory business logic
	 */
	public InventoryController(InventoryService inventoryService) {

		this.inventoryService = inventoryService;
	}

	/**
	 * Opens the Inventory Management page.
	 *
	 * @return inventory management template
	 */
	@GetMapping("/inventory")
	public String inventoryManagement() {
		return "owner-inventory";
	}

	/**
	 * Retrieves all active inventory items.
	 *
	 * @return list of inventory items
	 */
	@GetMapping("/api/inventory")
	@ResponseBody
	public List<InventoryItem> getAllItems() {

		return inventoryService.getAllItems();
	}

	/**
	 * Retrieves an individual inventory item.
	 *
	 * @param id the inventory item identifier
	 * @return the requested inventory item
	 */
	@GetMapping("/api/inventory/{id}")
	@ResponseBody
	public InventoryItem getItem(@PathVariable Long id) {

		return inventoryService.getItemById(id);
	}

	/**
	 * Creates a new inventory item.
	 *
	 * @param item submitted inventory information
	 * @return the newly created inventory item
	 */
	@PostMapping("/api/inventory")
	@ResponseBody
	public ResponseEntity<InventoryItem> addItem(@RequestBody InventoryItem item) {

		return ResponseEntity.status(HttpStatus.CREATED).body(inventoryService.addItem(item));
	}

	/**
	 * Updates an existing inventory item.
	 *
	 * @param id   the inventory item identifier
	 * @param item updated inventory information
	 * @return the updated inventory item
	 */
	@PutMapping("/api/inventory/{id}")
	@ResponseBody
	public InventoryItem updateItem(@PathVariable Long id, @RequestBody InventoryItem item) {

		return inventoryService.updateItem(id, item);
	}

	/**
	 * Adds stock to an inventory item.
	 *
	 * @param id      the inventory item identifier
	 * @param request the additional stock quantity
	 * @return the updated inventory item
	 */
	@PatchMapping("/api/inventory/{id}/restock")
	@ResponseBody
	public InventoryItem restockItem(@PathVariable Long id, @RequestBody Map<String, BigDecimal> request) {

		return inventoryService.restockItem(id, request.get("quantity"));
	}

	/**
	 * Adjusts an inventory item's stock quantity.
	 *
	 * @param id      the inventory item identifier
	 * @param request the positive or negative stock adjustment
	 * @return the updated inventory item
	 */
	@PatchMapping("/api/inventory/{id}/adjust")
	@ResponseBody
	public InventoryItem adjustStock(@PathVariable Long id, @RequestBody Map<String, BigDecimal> request) {

		return inventoryService.adjustStock(id, request.get("adjustment"));
	}

	/**
	 * Archives an inventory item.
	 *
	 * @param id the inventory item identifier
	 * @return confirmation of removal
	 */
	@DeleteMapping("/api/inventory/{id}")
	@ResponseBody
	public ResponseEntity<Map<String, String>> removeItem(@PathVariable Long id) {

		inventoryService.removeItem(id);

		return ResponseEntity.ok(Map.of("message", "Inventory item removed successfully."));
	}

	/**
	 * Retrieves low-stock and out-of-stock alerts.
	 *
	 * @return list of inventory items requiring attention
	 */
	@GetMapping("/api/inventory/alerts")
	@ResponseBody
	public List<InventoryItem> getStockAlerts() {

		return inventoryService.getStockAlerts();
	}

	/**
	 * Retrieves inventory summary information.
	 *
	 * @return inventory item counts by stock status
	 */
	@GetMapping("/api/inventory/summary")
	@ResponseBody
	public Map<String, Long> getInventorySummary() {

		return inventoryService.getInventorySummary();
	}

	/**
	 * Handles invalid inventory management requests.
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
	 * Handles conflicting simultaneous inventory updates.
	 *
	 * @param exception the optimistic locking exception
	 * @return HTTP 409 response requesting the user to retry
	 */
	@ExceptionHandler(OptimisticLockingFailureException.class)
	@ResponseBody
	public ResponseEntity<Map<String, String>> handleStockConflict(OptimisticLockingFailureException exception) {

		return ResponseEntity.status(HttpStatus.CONFLICT).body(
				Map.of("message", "Inventory was updated by another request. " + "Please refresh and try again."));
	}

	/**
	 * Retrieves complete inventory transaction history.
	 *
	 * @return list of historical inventory transactions
	 */
	@GetMapping("/api/inventory/history")
	@ResponseBody
	public List<InventoryTransaction> getTransactionHistory() {

		return inventoryService.getTransactionHistory();
	}

	/**
	 * Retrieves transaction history for a specific inventory item.
	 *
	 * @param id the inventory item identifier
	 * @return transaction history for the specified item
	 */
	@GetMapping("/api/inventory/{id}/history")
	@ResponseBody
	public List<InventoryTransaction> getItemHistory(@PathVariable Long id) {

		return inventoryService.getItemHistory(id);
	}

}
