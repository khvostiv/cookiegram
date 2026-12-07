package com.cookiegram.controller;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import com.cookiegram.service.StaffOrderService;

import lombok.RequiredArgsConstructor;

/**
 * Provides delivery and order-taking staff pages,
 * order management and staff assignment APIs.
 *
 */
@Controller
@RequiredArgsConstructor
public class StaffOrderController {

    private final StaffOrderService service;

    /**
     * Displays the delivery staff login page.
     */
    @GetMapping("/delivery-login")
    public String deliveryLogin() {

        return "delivery-login";
    }

    /**
     * Displays the order-taking staff login page.
     */
    @GetMapping("/order-taking-login")
    public String orderTakingLogin() {

        return "order-taking-login";
    }

    /**
     * Opens the delivery staff dashboard.
     */
    @GetMapping("/delivery")
    public String deliveryDashboard() {

        return "delivery-dashboard";
    }

    /**
     * Opens the order-taking staff dashboard.
     */
    @GetMapping("/order-taking")
    public String orderTakingDashboard() {

        return "order-taking-dashboard";
    }

    /**
     * Opens the order management page.
     */
    @GetMapping("/order-taking/orders")
    public String orderTakingOrders() {

        return "order-taking-orders";
    }

    /**
     * Opens the staff payment status page.
     */
    @GetMapping("/order-taking/payment-status")
    public String staffPaymentStatusPage() {

        return "order-taking-payment-status";
    }

    /**
     * Opens an assigned delivery order.
     */
    @GetMapping({
            "/delivery/order",
            "/delivery/order-details"
    })
    public String deliveryOrderPage(
            @RequestParam("id") Long id,
            Principal principal,
            Model model) {

        service.deliveryDetails(id, principal.getName());

        model.addAttribute("orderId", id);

        return "delivery-order-details";
    }

    /**
     * Opens the existing assigned inquiries page.
     */
    @GetMapping({
            "/delivery/inquiries",
            "/order-taking/inquiries",
            "/baker/inquiries"
    })
    public String staffInquiriesPage() {

        return "staff-inquiries";
    }

    /**
     * Retrieves existing staff assignments.
     */
    @GetMapping("/owner/api/orders/{id}/assignment")
    @ResponseBody
    public Map<String, Object> getAssignments(
            @PathVariable("id") Long id,
            Principal principal) {

        return service.getAssignments(
                id, principal.getName());
    }

    /**
     * Assigns or reassigns a staff member to an order.
     */
    @PatchMapping("/owner/api/orders/{id}/assignment")
    @ResponseBody
    public Map<String, Object> assignOrder(
            @PathVariable("id") Long id,
            @RequestBody Map<String, Object> input,
            Principal principal) {

        if (!input.containsKey("staffId")
                || !(input.get("role") instanceof String role)) {

            throw new IllegalArgumentException(
                    "Role and staffId are required.");
        }

        Long staffId = input.get("staffId") == null
                ? null
                : Long.valueOf(input.get("staffId").toString());

        return service.assign(
                id, role, staffId, principal.getName());
    }

    /**
     * Retrieves deliveries assigned to the
     * authenticated delivery staff member.
     */
    @GetMapping("/delivery/api/orders")
    @ResponseBody
    public List<Map<String, Object>> deliveryOrders(
            Principal principal) {

        return service.assignedDeliveries(
                principal.getName());
    }

    /**
     * Retrieves an assigned delivery's details.
     */
    @GetMapping("/delivery/api/orders/{id}")
    @ResponseBody
    public Map<String, Object> deliveryDetails(
            @PathVariable("id") Long id,
            Principal principal) {

        return service.deliveryDetails(
                id, principal.getName());
    }

    /**
     * Updates the status of an assigned delivery.
     */
    @PatchMapping("/delivery/api/orders/{id}/status")
    @ResponseBody
    public Map<String, Object> updateDeliveryStatus(
            @PathVariable("id") Long id,
            @RequestBody StaffOrderService.DeliveryUpdate input,
            Principal principal) {

        return service.updateDelivery(
                id, input, principal.getName());
    }

    /**
     * Lists customer orders for order-taking staff.
     */
    @GetMapping("/order-taking/api/orders")
    @ResponseBody
    public List<Map<String, Object>> customerOrders(
            Principal principal) {

        return service.customerOrders(
                principal.getName());
    }

    /**
     * Retrieves selected customer order details.
     */
    @GetMapping("/order-taking/api/orders/{id}")
    @ResponseBody
    public Map<String, Object> customerOrderDetails(
            @PathVariable("id") Long id,
            Principal principal) {

        return service.customerOrderDetails(
                id, principal.getName());
    }

    /**
     * Creates a validated staff-assisted guest pickup order.
     */
    @PostMapping("/order-taking/api/orders")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> createPickup(
            @RequestBody StaffOrderService.AssistedPickup input,
            Principal principal) {

        return ResponseEntity.ok(
                service.createPickup(
                        input, principal.getName()));
    }

    /**
     * Returns validation errors without exposing
     * internal application information.
     */
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>> invalid(
            IllegalArgumentException ex) {

        return ResponseEntity.badRequest().body(
                Map.of("message",
                        Objects.toString(
                                ex.getMessage(),
                                "Invalid request.")));
    }

    /**
     * Prevents unauthorized staff operations.
     */
    @ExceptionHandler(SecurityException.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>> forbidden(
            SecurityException ex) {

        return ResponseEntity.status(403).body(
                Map.of("message", "Access denied."));
    }

    /**
     * Handles conflicting operations.
     */
    @ExceptionHandler(IllegalStateException.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>> conflict(
            IllegalStateException ex) {

        return ResponseEntity.status(409).body(
                Map.of("message",
                        "The operation could not be completed."));
    }
}