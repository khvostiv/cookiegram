package com.cookiegram.controller;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import com.cookiegram.service.AccountManagementService;
import com.cookiegram.service.AccountManagementService.*;
import jakarta.servlet.http.HttpSession;

/**
 * Exposes staff and account operations through existing role-protected
 * paths.
 */
@Controller
public class AccountManagementController {
	private final AccountManagementService service;

	public AccountManagementController(AccountManagementService service) {
		this.service = service;
	}

	@GetMapping("/owner/staff")
	public String staffPage() {
		return "owner-staff";
	}

	@GetMapping("/owner/account-settings")
	public String accountPage() {
		return "owner-account-settings";
	}

	@GetMapping("/owner/api/staff")
	@ResponseBody
	public List<StaffView> list(@RequestParam(required = false) String search,
			@RequestParam(required = false) String role, @RequestParam(required = false) Boolean active) {
		return service.list(search, role, active);
	}

	@GetMapping("/owner/api/staff/{id}")
	@ResponseBody
	public StaffView get(@PathVariable Long id) {
		return service.get(id);
	}

	@PostMapping("/owner/api/staff")
	@ResponseBody
	public ResponseEntity<StaffView> add(@RequestBody StaffInput input) {
		return ResponseEntity.status(201).body(service.add(input));
	}

	@PutMapping("/owner/api/staff/{id}")
	@ResponseBody
	public StaffView update(@PathVariable Long id, @RequestBody StaffInput input) {
		return service.update(id, input);
	}

	@PostMapping("/owner/api/staff/{id}/password")
	@ResponseBody
	public Map<String, String> resetStaffPassword(Principal p, @PathVariable Long id, @RequestBody PasswordInput input) {
		service.resetStaffPassword(p.getName(), id, input);
		return Map.of("message", "Staff password updated.");
	}

	public record Activation(Boolean active) {
	}

	@PatchMapping("/owner/api/staff/{id}/activation")
	@ResponseBody
	public StaffView active(@PathVariable Long id, @RequestBody Activation input) {
		if (input.active() == null)
			throw new IllegalArgumentException("Active is required.");
		return service.activation(id, input.active());
	}

	@DeleteMapping("/owner/api/staff/{id}")
	@ResponseBody
	public StaffView remove(@PathVariable Long id) {
		return service.activation(id, false);
	}

	@GetMapping("/owner/api/account")
	@ResponseBody
	public AccountView owner(Principal p) {
		return service.ownerAccount(p.getName());
	}

	@PutMapping("/owner/api/account")
	@ResponseBody
	public AccountView ownerProfile(Principal p, @RequestBody ProfileInput input) {
		return service.ownerProfile(p.getName(), input);
	}

	/**
	 * Changes the owner's password and ends the current session.
	 *
	 * @param p authenticated owner
	 * @param input password change request
	 * @param session current login session
	 * @return password change confirmation
	 */
	@PostMapping("/owner/api/account/password")
	@ResponseBody
	public Map<String, String> ownerPassword(
	        Principal p,
	        @RequestBody PasswordInput input,
	        HttpSession session) {

	    service.ownerPassword(p.getName(), input);

	    org.springframework.security.core.context
	            .SecurityContextHolder.clearContext();

	    session.invalidate();

	    return Map.of(
	            "message",
	            "Password updated. Please sign in again.");
	}

	@GetMapping("/customer/api/account")
	@ResponseBody
	public AccountView customer(Principal p) {
		return service.customerAccount(p.getName());
	}

	@PutMapping("/customer/api/account")
	@ResponseBody
	public AccountView customerProfile(Principal p, @RequestBody ProfileInput input) {
		return service.customerProfile(p.getName(), input);
	}

	@PostMapping("/customer/api/account/password")
	@ResponseBody
	public Map<String, String> customerPassword(Principal p, @RequestBody PasswordInput input, HttpSession session) {
		service.customerPassword(p.getName(), input);
		org.springframework.security.core.context.SecurityContextHolder.clearContext();
		session.invalidate();
		return Map.of("message", "Password updated. Please sign in again.");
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

	/**
	 * Retrieves staff account and active assignment counts.
	 *
	 * Assignment counts currently cover unresolved
	 * customer inquiries.
	 *
	 * @return staff management summary
	 */
	@GetMapping("/owner/api/staff/summary")
	@ResponseBody
	public Map<String, Object> staffSummary() {

	    var list = service.list(null, null, null);

	    long active = list.stream()
	            .filter(StaffView::active)
	            .count();

	    long pendingAssignments = list.stream()
	            .mapToLong(StaffView::activeAssignmentCount)
	            .sum();

	    return Map.of(
	            "total", list.size(),
	            "active", active,
	            "inactive", list.size() - active,
	            "pendingAssignments", pendingAssignments);
	}

	
	/**
	 * Starts secure login email verification.
	 *
	 * @param p authenticated owner
	 * @param input email change request
	 * @param session current session
	 * @return verification confirmation
	 */
	@PostMapping("/owner/api/account/email/start")
	@ResponseBody
	public ResponseEntity<Map<String, String>> startEmailChange(
	        Principal p,
	        @RequestBody EmailChangeInput input,
	        HttpSession session) {

	    try {

	        service.startOwnerEmailChange(
	                p.getName(), input, session);

	        return ResponseEntity.ok(
	                Map.of("message",
	                    "Verification codes sent to both email addresses."));

	    } catch (IllegalStateException ex) {

	        return ResponseEntity.status(503).body(
	                Map.of("message", ex.getMessage()));
	    }
	}

	/**
	 * Confirms a verified login email change.
	 *
	 * @param p authenticated owner
	 * @param input verification codes
	 * @param session current session
	 * @return updated account
	 */
	@PostMapping("/owner/api/account/email/confirm")
	@ResponseBody
	public AccountView confirmEmailChange(
	        Principal p,
	        @RequestBody EmailConfirmationInput input,
	        HttpSession session) {

	    AccountView updated =
	            service.confirmOwnerEmailChange(
	                    p.getName(), input, session);

	    org.springframework.security.core.context
	            .SecurityContextHolder.clearContext();

	    session.invalidate();

	    return updated;
	}
}
