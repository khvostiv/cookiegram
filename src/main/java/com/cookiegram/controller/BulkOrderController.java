package com.cookiegram.controller;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import lombok.RequiredArgsConstructor;
import com.cookiegram.model.BulkOrderRequest;
import com.cookiegram.service.BulkOrderService;
import com.cookiegram.service.BulkOrderService.*;

/** Bulk request management APIs. */
@Controller
@RequiredArgsConstructor
public class BulkOrderController {
	private final BulkOrderService service;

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
	public BulkOrderRequest review(@PathVariable Long id, @RequestBody ReviewInput i) {
		return service.review(id, i);
	}

	@GetMapping("/customer/api/bulk-orders")
	@ResponseBody
	public List<CustomerBulkView> customer(Principal p) {
		return service.customerList(p.getName()).stream().map(service::customerView).toList();
	}

	@PostMapping("/customer/api/bulk-orders")
	@ResponseBody
	public ResponseEntity<CustomerBulkView> submit(Principal p, @RequestBody BulkInput i) {
		return ResponseEntity.status(201).body(service.customerView(service.submit(p.getName(), i)));
	}

	@ExceptionHandler(IllegalArgumentException.class)
	@ResponseBody
	public ResponseEntity<Map<String, String>> invalid(IllegalArgumentException e) {
		return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
	}

	@ExceptionHandler(SecurityException.class)
	@ResponseBody
	public ResponseEntity<Map<String, String>> forbidden(SecurityException e) {
		return ResponseEntity.status(403).body(Map.of("message", e.getMessage()));
	}

	@PostMapping("/owner/api/bulk-orders/{id}/confirm-pickup")
	@ResponseBody
	public BulkOrderRequest confirmPickup(@PathVariable Long id, @RequestBody ConfirmInput input) {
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
		Map<String, Object> result = new java.util.LinkedHashMap<>();
		result.put("total", list.size());
		for (String s : java.util.List.of("Pending", "Under Review", "Adjustments Requested", "Confirmed", "Declined",
				"Cancelled"))
			result.put(s, list.stream().filter(r -> s.equals(r.getStatus())).count());
		return result;
	}

}
