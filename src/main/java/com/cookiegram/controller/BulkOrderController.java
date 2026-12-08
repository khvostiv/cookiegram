package com.cookiegram.controller;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import lombok.RequiredArgsConstructor;
import jakarta.servlet.http.HttpSession;
import com.cookiegram.service.OrderService.BulkPaymentResult;

import com.cookiegram.model.BulkOrderRequest;
import com.cookiegram.service.BulkOrderService;
import com.cookiegram.service.BulkOrderService.*;

@Controller
@RequiredArgsConstructor
public class BulkOrderController {

    private final BulkOrderService service;

    public record GuestTrackingInput(String trackingToken) {
    }

    @GetMapping("/customer/bulk-orders")
    public String customerPage() {
        return "customer-bulk-orders";
    }

    @GetMapping("/bulk-orders")
    public String guestPage() {
        return "customer-bulk-orders";
    }

    @GetMapping("/owner/bulk-orders")
    public String page() {
        return "owner-bulk-orders";
    }

    @GetMapping("/owner/api/bulk-orders")
    @ResponseBody
    public List<BulkOrderRequest> list() {
        return service.list();
    }

    @GetMapping("/owner/api/bulk-orders/{id}/availability")
    @ResponseBody
    public Availability availability(@PathVariable Long id) {
        return service.availability(id);
    }

    @PatchMapping("/owner/api/bulk-orders/{id}")
    @ResponseBody
    public BulkOrderRequest review(
            @PathVariable Long id,
            @RequestBody ReviewInput input) {

        return service.review(id, input);
    }

    @GetMapping("/customer/api/bulk-orders")
    @ResponseBody
    public List<CustomerBulkView> customer(Principal principal) {

        if (principal == null) {
            throw new SecurityException(
                    "Please sign in to view your bulk requests.");
        }

        return service.customerList(principal.getName())
                .stream()
                .map(service::customerView)
                .toList();
    }

    @PostMapping("/customer/api/bulk-orders")
    @ResponseBody
    public ResponseEntity<CustomerBulkView> submit(
            Principal principal,
            @RequestBody BulkInput input) {

        if (principal == null) {
            throw new SecurityException(
                    "Please sign in to submit your bulk request.");
        }

        return ResponseEntity.status(201)
                .body(service.customerView(
                        service.submit(principal.getName(), input)));
    }

    @PostMapping("/api/bulk-orders/guest")
    @ResponseBody
    public ResponseEntity<GuestBulkResult> submitGuest(
            @RequestBody GuestBulkInput input) {

        return ResponseEntity.status(201)
                .header("Cache-Control", "no-store")
                .body(service.submitGuest(input));
    }

    @PostMapping("/api/bulk-orders/guest/track")
    @ResponseBody
    public ResponseEntity<CustomerBulkView> trackGuest(
            @RequestBody GuestTrackingInput input, HttpSession session) {

        if (input == null || input.trackingToken() == null) {
            throw new IllegalArgumentException(
                    "Please enter your tracking code.");
        }

        CustomerBulkView view = service.trackGuest(input.trackingToken().trim());
        if (view.linkedOrderId() != null) {
            session.setAttribute("cookiegram.guest.order." + view.linkedOrderId(), Boolean.TRUE);
        }
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(view);
    }

    @PostMapping("/customer/api/bulk-orders/{id}/payment")
    @ResponseBody
    public ResponseEntity<BulkPaymentResult> startCustomerPayment(@PathVariable Long id, Principal principal) {
        if (principal == null) throw new SecurityException("Please sign in.");
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                .body(service.startCustomerPayment(id, principal.getName()));
    }

    public record GuestPaymentInput(Long id, String trackingToken) {}

    @PostMapping("/api/bulk-orders/guest/payment")
    @ResponseBody
    public ResponseEntity<BulkPaymentResult> startGuestPayment(@RequestBody GuestPaymentInput input, HttpSession session) {
        if (input == null || input.id() == null || input.trackingToken() == null) {
            throw new IllegalArgumentException("Request and tracking code are required.");
        }
        CustomerBulkView view = service.trackGuest(input.trackingToken().trim());
        BulkPaymentResult result = service.startGuestPayment(input.id(), input.trackingToken());
        session.setAttribute("cookiegram.guest.order." + view.linkedOrderId(), Boolean.TRUE);
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(result);
    }

    @PostMapping("/owner/api/bulk-orders/{id}/confirm-pickup")
    @ResponseBody
    public BulkOrderRequest confirmPickup(
            @PathVariable Long id,
            @RequestBody ConfirmInput input) {

        return service.confirmPickup(id, input);
    }

    @GetMapping("/owner/api/bulk-orders/{id}/status")
    @ResponseBody
    public Map<String, Object> status(@PathVariable Long id) {

        return service.linkedStatus(id);
    }

    @GetMapping("/owner/api/bulk-orders/summary")
    @ResponseBody
    public Map<String, Object> summary() {

        var list = service.list();

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("total", list.size());

        for (String status : List.of(
                "Pending",
                "Under Review",
                "Adjustments Requested",
                "Approved",
                "Confirmed",
                "Declined",
                "Cancelled")) {

            result.put(
                    status,
                    list.stream()
                            .filter(r -> status.equals(r.getStatus()))
                            .count());
        }

        return result;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>> invalid(
            IllegalArgumentException e) {

        return ResponseEntity.badRequest()
                .body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>> unavailable(IllegalStateException e) {
        return ResponseEntity.status(503).body(Map.of("message",
                "Unable to complete the request. Please try again or contact CookieGram."));
    }

    @ExceptionHandler(SecurityException.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>> forbidden(
            SecurityException e) {

        return ResponseEntity.status(403)
                .body(Map.of("message", e.getMessage()));
    }
}