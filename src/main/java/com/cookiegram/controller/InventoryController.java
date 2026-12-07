package com.cookiegram.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.dao.OptimisticLockingFailureException;

import com.cookiegram.model.InventoryItem;
import com.cookiegram.model.InventoryTransaction;
import com.cookiegram.service.InventoryService;

/**
 * Handles owner-side CookieGram inventory management requests.
 *
 * Supports inventory items, restocking, adjustments,
 * supplier information, alerts and transaction history.
 *
 */
@Controller
@RequestMapping("/owner")
public class InventoryController {

    private final InventoryService inventoryService;

    /**
     * Constructs the inventory controller.
     *
     * @param inventoryService inventory business service
     */
    public InventoryController(
            InventoryService inventoryService) {

        this.inventoryService = inventoryService;
    }

    /**
     * Represents a restocking request.
     *
     * @param quantity additional stock quantity
     * @param supplier optional supplier
     * @param restockDate optional stock receipt date
     * @param reason optional restock reason
     * @param notes optional notes
     * @param unit optional measurement unit
     */
    public record RestockRequest(
            BigDecimal quantity,
            String supplier,
            LocalDate restockDate,
            String reason,
            String notes,
            String unit) {
    }

    /**
     * Represents a stock adjustment request.
     *
     * @param adjustment positive or negative adjustment
     * @param reason optional adjustment reason
     * @param notes optional notes
     * @param unit optional measurement unit
     */
    public record AdjustmentRequest(
            BigDecimal adjustment,
            String reason,
            String notes,
            String unit) {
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
     * @return inventory items
     */
    @GetMapping("/api/inventory")
    @ResponseBody
    public List<InventoryItem> getAllItems() {

        return inventoryService.getAllItems();
    }

    /**
     * Retrieves an individual inventory item.
     *
     * @param id inventory item identifier
     * @return matching inventory item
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
     * @return newly created inventory item
     */
    @PostMapping("/api/inventory")
    @ResponseBody
    public ResponseEntity<InventoryItem> addItem(
            @RequestBody InventoryItem item) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(inventoryService.addItem(item));
    }

    /**
     * Updates existing inventory information.
     *
     * @param id inventory item identifier
     * @param item updated inventory information
     * @return updated inventory item
     */
    @PutMapping("/api/inventory/{id}")
    @ResponseBody
    public InventoryItem updateItem(
            @PathVariable Long id,
            @RequestBody InventoryItem item) {

        return inventoryService.updateItem(id, item);
    }

    /**
     * Restocks an inventory item and records transaction metadata.
     *
     * @param id inventory item identifier
     * @param request submitted restocking information
     * @return updated inventory item
     */
    @PatchMapping("/api/inventory/{id}/restock")
    @ResponseBody
    public InventoryItem restockItem(
            @PathVariable Long id,
            @RequestBody RestockRequest request) {

        return inventoryService.restockItem(
                id,
                request.quantity(),
                request.supplier(),
                request.restockDate(),
                request.reason(),
                request.notes(),
                request.unit());
    }

    /**
     * Adjusts stock and records adjustment reasons and notes.
     *
     * @param id inventory item identifier
     * @param request submitted adjustment information
     * @return updated inventory item
     */
    @PatchMapping("/api/inventory/{id}/adjust")
    @ResponseBody
    public InventoryItem adjustStock(
            @PathVariable Long id,
            @RequestBody AdjustmentRequest request) {

        return inventoryService.adjustStock(
                id,
                request.adjustment(),
                request.reason(),
                request.notes(),
                request.unit());
    }

    /**
     * Archives an inventory item.
     *
     * @param id inventory item identifier
     * @return removal confirmation
     */
    @DeleteMapping("/api/inventory/{id}")
    @ResponseBody
    public ResponseEntity<Map<String, String>> removeItem(
            @PathVariable Long id) {

        inventoryService.removeItem(id);

        return ResponseEntity.ok(
                Map.of("message",
                    "Inventory item removed successfully."));
    }

    /**
     * Retrieves low-stock and out-of-stock alerts.
     *
     * @return inventory items requiring attention
     */
    @GetMapping("/api/inventory/alerts")
    @ResponseBody
    public List<InventoryItem> getStockAlerts() {

        return inventoryService.getStockAlerts();
    }

    /**
     * Retrieves inventory summary counts.
     *
     * @return inventory summary
     */
    @GetMapping("/api/inventory/summary")
    @ResponseBody
    public Map<String, Long> getInventorySummary() {

        return inventoryService.getInventorySummary();
    }

    /**
     * Retrieves complete inventory transaction history.
     *
     * @return historical inventory transactions
     */
    @GetMapping("/api/inventory/history")
    @ResponseBody
    public List<InventoryTransaction> getTransactionHistory() {

        return inventoryService.getTransactionHistory();
    }

    /**
     * Retrieves inventory history for an individual item.
     *
     * @param id inventory item identifier
     * @return matching transaction history
     */
    @GetMapping("/api/inventory/{id}/history")
    @ResponseBody
    public List<InventoryTransaction> getItemHistory(
            @PathVariable Long id) {

        return inventoryService.getItemHistory(id);
    }

    /**
     * Handles invalid inventory requests.
     *
     * @param exception validation exception
     * @return HTTP 400 error response
     */
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>>
            handleValidationError(
                    IllegalArgumentException exception) {

        return ResponseEntity.badRequest()
                .body(Map.of("message",
                        exception.getMessage()));
    }

    /**
     * Handles conflicting simultaneous inventory updates.
     *
     * @param exception optimistic locking exception
     * @return HTTP 409 conflict response
     */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>>
            handleStockConflict(
                    OptimisticLockingFailureException exception) {

        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of(
                    "message",
                    "Inventory was updated by another request. "
                    + "Please refresh and try again."));
    }
}