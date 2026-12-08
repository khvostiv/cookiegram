
package com.cookiegram.controller;

import java.security.Principal;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.cookiegram.model.Customer;
import com.cookiegram.model.Order;
import com.cookiegram.service.CustomerPasswordResetService;
import com.cookiegram.service.PasswordResetRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import com.cookiegram.service.CustomerService;
import com.cookiegram.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Controller
@RequiredArgsConstructor
@Slf4j
public class CustomerController {
	private final CustomerService customerService;
	private final OrderService orderService;
	private final CustomerPasswordResetService passwordResetService;
	private final PasswordResetRateLimiter passwordResetRateLimiter = new PasswordResetRateLimiter();

	@PostMapping("/register")
	public String registerCustomer(@RequestParam String firstName, @RequestParam String lastName,
			@RequestParam String email, @RequestParam String password, @RequestParam String confirmPassword,
			RedirectAttributes redirectAttributes) {
		if (!password.equals(confirmPassword)) {
			redirectAttributes.addFlashAttribute("registrationError", "Passwords must match.");
			return "redirect:/register";
		}

		try {
			customerService.registerCustomer(firstName, lastName, email, password);
			redirectAttributes.addFlashAttribute("registrationSuccess", "Account created successfully. Please log in.");
			return "redirect:/login";
		} catch (IllegalArgumentException e) {
			redirectAttributes.addFlashAttribute("registrationError", e.getMessage());
			return "redirect:/register";
		}
	}

	@PostMapping("/forgot-password")
	public String requestPasswordReset(@RequestParam String email, HttpServletRequest request) {
		if (passwordResetRateLimiter.allow(request.getRemoteAddr(), email)) {
			try {
				passwordResetService.requestPasswordReset(email);
			} catch (MailException | IllegalStateException e) {
				log.error("Password reset email failed: {}", e.getClass().getSimpleName());
			}
		}
		return "redirect:/forgot-password?requested";
	}

	@GetMapping("/reset-password")
	public String showResetPassword(@RequestParam(required = false) String token, Model model) {
		model.addAttribute("token", token);
		model.addAttribute("validToken", passwordResetService.isValidToken(token));
		return "reset-password";
	}

	@PostMapping("/reset-password")
	public String resetPassword(@RequestParam(required = false) String token, @RequestParam String password,
			@RequestParam String confirmPassword, Model model) {
		if (!password.equals(confirmPassword)) {
			model.addAttribute("error", "Passwords must match.");
		} else {
			try {
				passwordResetService.resetPassword(token, password);
				return "redirect:/login?resetSuccess";
			} catch (IllegalArgumentException e) {
				model.addAttribute("error", e.getMessage());
			}
		}

		model.addAttribute("token", token);
		model.addAttribute("validToken", passwordResetService.isValidToken(token));
		return "reset-password";
	}

	@GetMapping("/customer/account")
	public String customerAccount(Principal principal, Model model) {
		Customer customer = customerService.findByEmail(principal.getName()).orElseThrow();

		model.addAttribute("customer", customer);
		return "customer-account";
	}

	@GetMapping("/customer/orders")
	public String customerOrders(Principal principal, Model model) {

	    model.addAttribute("orders",
	            orderService.getOrdersForCustomer(principal.getName()));

	    return "customer-order-history";
	}

	@GetMapping("/customer/order")
	public String customerOrder(@RequestParam Long id,
	                            Principal principal,
	                            Model model) {

	    Order order = orderService
	            .getCustomerOrderById(id, principal.getName())
	            .orElseThrow();

	    model.addAttribute("order", order);

	    model.addAttribute("orderChangeEligible",
	            orderService.isOrderChangeEligible(order));

	    return "customer-order-details";
	}

	@GetMapping("/customer/order/reorder")
	public String reorder(@RequestParam Long id, Principal principal, Model model,
			RedirectAttributes redirectAttributes) {
		Order reorder = orderService.prepareReorder(id, principal.getName()).orElse(null);

		if (reorder == null) {
			redirectAttributes.addFlashAttribute("orderError", "Original order or product is unavailable for regular reordering. Please select a product from the shop or contact support.");
			return "redirect:/customer/orders";
		}

		model.addAttribute("reorder", reorder);
		return "cookie-details";
	}
}
