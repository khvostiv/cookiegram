package com.cookiegram.controller;

import java.time.LocalDate;
import java.util.UUID;

import com.cookiegram.service.PaymentService;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import java.security.Principal;

import com.cookiegram.service.CustomerService;
import java.util.List;

import org.springframework.stereotype.Controller;
import java.time.format.DateTimeParseException;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.cookiegram.model.Order;
import com.cookiegram.service.OrderService;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RequestBody;

import org.springframework.security.web.csrf.CsrfToken;
import java.math.BigDecimal;

/**
 * Handles CookieGram order-related web requests.
 *
 * Manages customer checkout, order confirmation, Owner and Baker order views,
 * employee status updates, and Stripe payment callbacks.
 */
@Controller
public class OrderController {

	private final OrderService orderService;
	private final CustomerService customerService;
	private final PaymentService paymentService;

	/**
	 * Creates the order controller with its required services.
	 *
	 * @param orderService    service for order business logic
	 * @param customerService service for customer account operations
	 * @param paymentService  service for payment and Stripe operations
	 */
	public OrderController(OrderService orderService, CustomerService customerService, PaymentService paymentService) {

		this.orderService = orderService;
		this.customerService = customerService;
		this.paymentService = paymentService;
	}

	/**
	 * Displays the payment page.
	 *
	 * @return payment page
	 */
	@GetMapping("/payment")
	public String paymentPage() {
		return "payment";
	}

	/**
	 * Displays the gift-recipient information page.
	 *
	 * @return gift-recipient page
	 */
	@GetMapping("/gift-recipient")
	public String giftRecipientPage() {
		return "gift-recipient";
	}

	/**
	 * Displays confirmation information for a completed order.
	 *
	 * @param orderNumber customer-facing order number
	 * @param model       Spring MVC model
	 * @return order confirmation page, or home if the order is not found
	 */
	@GetMapping("/order-confirmation")
	public String orderConfirmationPage(@RequestParam("orderNumber") String orderNumber, Model model,
			Principal principal, jakarta.servlet.http.HttpSession browserSession) {

		return orderService.getOrderByOrderNumber(orderNumber)
				.filter(order -> canAccessOrder(order, principal, browserSession)).map(order -> {
					model.addAttribute("order", order);
					return "order-confirmation";
				}).orElse("redirect:/");
	}

	/**
	 * Displays customer orders on the Owner dashboard.
	 *
	 * Supports database-backed searching and filtering using the existing order
	 * management service.
	 *
	 * @param status       optional order status filter
	 * @param orderMethod  optional pickup or delivery filter
	 * @param requiredDate optional fulfilment date filter
	 * @param orderNumber  optional order number search
	 * @param model        Spring MVC model
	 * @return Owner dashboard page
	 */
	@GetMapping("/owner")
	public String ownerDashboard(@RequestParam(value = "status", defaultValue = "") String status,

			@RequestParam(value = "orderMethod", defaultValue = "") String orderMethod,

			@RequestParam(value = "requiredDate", required = false) LocalDate requiredDate,

			@RequestParam(value = "orderNumber", defaultValue = "") String orderNumber,

			Model model) {

		List<Order> orders = orderService.getFilteredOrders(status, orderMethod, requiredDate, orderNumber);

		model.addAttribute("orders", orders);
		model.addAttribute("today", LocalDate.now());

		// Preserve selected filters after searching.
		model.addAttribute("selectedStatus", status);
		model.addAttribute("selectedOrderMethod", orderMethod);
		model.addAttribute("selectedDate", requiredDate);
		model.addAttribute("searchedOrderNumber", orderNumber);

		return "owner";
	}

	/**
	 * Displays the details and recorded status history of a selected customer order
	 * for the Owner.
	 *
	 * @param id    order identifier
	 * @param model Spring MVC model
	 * @return Owner order-details page
	 */
	@GetMapping("/owner/order")
	public String ownerOrder(@RequestParam("id") Long id, Model model) {

		return orderService.getOrderById(id).map(order -> {

			model.addAttribute("order", order);

			model.addAttribute("statusHistory", orderService.getOrderStatusHistory(id));

			return "owner-order";

		}).orElse("redirect:/owner");
	}

	/**
	 * Displays the Owner order-status update page.
	 *
	 * @param id    order ID
	 * @param model Spring MVC model
	 * @return Owner order-status page
	 */
	@GetMapping("/owner/order/status")
	public String ownerOrderStatus(@RequestParam("id") Long id, Model model) {

		return orderService.getOrderById(id).map(order -> {
			model.addAttribute("order", order);
			return "owner-order-status";
		}).orElse("redirect:/owner");
	}

	/**
	 * Updates an order status from the Owner dashboard.
	 *
	 * @param id                 order ID
	 * @param orderStatus        requested status
	 * @param redirectAttributes stores success or error messages
	 * @return redirect to the order details or status page
	 */
	@PostMapping("/owner/order/status")
	public String updateOwnerOrderStatus(@RequestParam("id") Long id, @RequestParam("orderStatus") String orderStatus,
			RedirectAttributes redirectAttributes) {

		try {

			orderService.updateOrderStatus(id, orderStatus);

			redirectAttributes.addFlashAttribute("successMessage", "Order status updated successfully.");

			return "redirect:/owner/order?id=" + id;

		} catch (IllegalArgumentException ex) {

			redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());

			return "redirect:/owner/order/status?id=" + id;
		}
	}

	/**
	 * Displays Baker orders using optional database-backed filters.
	 *
	 * @param status       order status filter
	 * @param orderMethod  pickup or delivery filter
	 * @param requiredDate required order date filter
	 * @param orderNumber  optional order number search
	 * @param model        Spring MVC model
	 * @return Baker dashboard page
	 */
	@GetMapping("/baker")
	public String bakerDashboard(@RequestParam(value = "status", defaultValue = "") String status,

			@RequestParam(value = "orderMethod", defaultValue = "") String orderMethod,

			@RequestParam(value = "requiredDate", required = false) LocalDate requiredDate,

			@RequestParam(value = "orderNumber", defaultValue = "") String orderNumber,

			Model model) {

		List<Order> orders = orderService.getFilteredOrders(status, orderMethod, requiredDate, orderNumber);

		model.addAttribute("orders", orders);
		model.addAttribute("today", LocalDate.now());

		// Keep selected filters visible after search
		model.addAttribute("selectedStatus", status);
		model.addAttribute("selectedOrderMethod", orderMethod);
		model.addAttribute("selectedDate", requiredDate);
		model.addAttribute("searchedOrderNumber", orderNumber);

		return "baker";
	}

	/**
	 * Displays the details of a selected order for the Baker.
	 *
	 * @param id    order ID
	 * @param model Spring MVC model
	 * @return Baker order-details page
	 */
	@GetMapping("/baker/order")
	public String bakerOrder(@RequestParam("id") Long id, Model model) {

		return orderService.getOrderById(id).map(order -> {
			model.addAttribute("order", order);
			return "baker-order";
		}).orElse("redirect:/baker");
	}

	/**
	 * Displays the Baker order-status update page.
	 *
	 * @param id    order ID
	 * @param model Spring MVC model
	 * @return Baker order-status page
	 */
	@GetMapping("/baker/order/status")
	public String bakerOrderStatus(@RequestParam("id") Long id, Model model) {

		return orderService.getOrderById(id).map(order -> {
			model.addAttribute("order", order);
			return "baker-order-status";
		}).orElse("redirect:/baker");
	}

	/**
	 * Updates an order status from the Baker dashboard.
	 *
	 * @param id                 order ID
	 * @param orderStatus        requested status
	 * @param redirectAttributes stores success or error messages
	 * @return redirect to the order details or status page
	 */
	@PostMapping("/baker/order/status")
	public String updateBakerOrderStatus(@RequestParam("id") Long id, @RequestParam("orderStatus") String orderStatus,
			RedirectAttributes redirectAttributes) {

		try {

			orderService.updateOrderStatus(id, orderStatus);

			redirectAttributes.addFlashAttribute("successMessage", "Order status updated successfully.");

			return "redirect:/baker/order?id=" + id;

		} catch (IllegalArgumentException ex) {

			redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());

			return "redirect:/baker/order/status?id=" + id;
		}
	}

	/**
	 * Processes a customer checkout submission.
	 *
	 * Builds the order from submitted form data, links the order to a registered
	 * customer when applicable, validates and saves the order, and either completes
	 * Pay at Pickup or redirects to Stripe Checkout.
	 *
	 * @param icingColor         selected icing colour
	 * @param cookieMessage      personalized cookie message
	 * @param quantity           order quantity
	 * @param orderMethod        pickup or delivery method
	 * @param requiredDate       requested pickup or delivery date
	 * @param requiredTime       requested pickup or delivery time
	 * @param firstName          customer first name
	 * @param lastName           customer last name
	 * @param email              customer email
	 * @param phone              customer phone number
	 * @param paymentMethod      selected payment method
	 * @param checkoutToken      token used to prevent duplicate checkout
	 *                           submissions
	 * @param deliveryStreet     delivery street address
	 * @param deliveryUnit       delivery unit number
	 * @param deliveryCity       delivery city
	 * @param deliveryProvince   delivery province
	 * @param deliveryPostalCode delivery postal code
	 * @param giftOrder          whether the order is a gift
	 * @param recipientName      gift recipient name
	 * @param recipientPhone     gift recipient phone number
	 * @param giftMessage        optional gift message
	 * @param giftInstructions   optional gift instructions
	 * @param principal          currently authenticated customer, if available
	 * @return redirect to confirmation, Stripe Checkout, or an error state
	 */
	@PostMapping("/guest/order")
	public String submitGuestOrder(@RequestParam(value = "productName", required = false) String productName,
			@RequestParam("icingColor") String icingColor, @RequestParam("cookieMessage") String cookieMessage,
			@RequestParam("quantity") int quantity, @RequestParam("orderMethod") String orderMethod,
			@RequestParam("requiredDate") String requiredDate,

			@RequestParam(value = "requiredTime", defaultValue = "Not specified") String requiredTime,

			@RequestParam("firstName") String firstName, @RequestParam("lastName") String lastName,
			@RequestParam("email") String email, @RequestParam("phone") String phone,

			@RequestParam(value = "paymentMethod", defaultValue = "PAY_AT_PICKUP") String paymentMethod,

			@RequestParam(value = "checkoutToken", defaultValue = "") String checkoutToken,

			@RequestParam(value = "deliveryStreet", defaultValue = "") String deliveryStreet,

			@RequestParam(value = "deliveryUnit", defaultValue = "") String deliveryUnit,

			@RequestParam(value = "deliveryCity", defaultValue = "") String deliveryCity,

			@RequestParam(value = "deliveryProvince", defaultValue = "") String deliveryProvince,

			@RequestParam(value = "deliveryPostalCode", defaultValue = "") String deliveryPostalCode,

			@RequestParam(value = "giftOrder", defaultValue = "false") boolean giftOrder,

			@RequestParam(value = "recipientName", defaultValue = "") String recipientName,

			@RequestParam(value = "recipientPhone", defaultValue = "") String recipientPhone,

			@RequestParam(value = "giftMessage", defaultValue = "") String giftMessage,

			@RequestParam(value = "giftInstructions", defaultValue = "") String giftInstructions,

			Principal principal, jakarta.servlet.http.HttpSession browserSession) {

		Order order = new Order();
		order.setProductName(productName);

		order.setIcingColor(icingColor);
		order.setCookieMessage(cookieMessage);
		order.setQuantity(quantity);

		order.setOrderMethod(orderMethod);
		try {

			order.setRequiredDate(LocalDate.parse(requiredDate));

		} catch (DateTimeParseException exception) {

			return "redirect:/order-review?validationError=true";
		}

		order.setRequiredTime(requiredTime);

		order.setFirstName(firstName);
		order.setLastName(lastName);
		order.setEmail(email);
		order.setPhone(phone);

		// Delivery information
		order.setDeliveryStreet(deliveryStreet);
		order.setDeliveryUnit(deliveryUnit);
		order.setDeliveryCity(deliveryCity);
		order.setDeliveryProvince(deliveryProvince);
		order.setDeliveryPostalCode(deliveryPostalCode);

		// Gift information
		order.setGiftOrder(giftOrder);
		order.setRecipientName(recipientName);
		order.setRecipientPhone(recipientPhone);
		order.setGiftMessage(giftMessage);
		order.setGiftInstructions(giftInstructions);

		// Link order to registered customer when logged in
		if (principal != null) {
			customerService.findByEmail(principal.getName()).ifPresent(order::setCustomer);
		}

		if (checkoutToken == null || checkoutToken.isBlank()) {

			checkoutToken = UUID.randomUUID().toString();
		}

		// Scope client-supplied idempotency tokens to this browser session.
		checkoutToken = scopedCheckoutToken(browserSession, checkoutToken, principal);
		Order savedOrder;

		try {

			savedOrder = orderService.createCheckoutOrder(order, paymentMethod, checkoutToken);

		} catch (IllegalArgumentException exception) {
			return "redirect:/order-review?validationError=true";
		}

		// A successful guest checkout grants access only in its originating browser.
		if (savedOrder.getCustomer() == null) {
			browserSession.setAttribute("cookiegram.guest.order." + savedOrder.getId(), Boolean.TRUE);
		}
		if ("Cancelled".equalsIgnoreCase(savedOrder.getStatus())
				|| "Payment Cancelled".equalsIgnoreCase(savedOrder.getStatus())) {
			return "redirect:/order-review?paymentError=true";
		}
		// Pay at Pickup finishes immediately
		if ("Pay at Pickup".equalsIgnoreCase(savedOrder.getPaymentMethod())) {

			return "redirect:/order-confirmation?orderNumber=" + savedOrder.getOrderNumber();
		}

		// Online Card goes to Stripe Checkout
		try {

			Session session;

			// Reuse an existing Stripe session when available.
			if (savedOrder.getStripeSessionId() != null && !savedOrder.getStripeSessionId().isBlank()) {

				session = paymentService.retrieveSession(savedOrder.getStripeSessionId());

				if (paymentService.isPaymentSuccessful(session)) {

					orderService.markPaymentPaid(session.getId());

					return "redirect:/order-confirmation?orderNumber=" + savedOrder.getOrderNumber();
				}

				if (!"open".equalsIgnoreCase(session.getStatus())) {

					return "redirect:/order-review?paymentError=true";
				}

			} else {

				session = paymentService.createCheckoutSession(savedOrder);
			}

			orderService.saveStripeSession(savedOrder.getId(), session.getId());

			return "redirect:" + session.getUrl();

		} catch (StripeException | IllegalStateException exception) {

			// Preserve the pending order and inventory reservation
			// until the Stripe payment status can be verified.

			return "redirect:/order-review?paymentError=true";
		}
	}

	/**
	 * Handles a successful return from Stripe Checkout.
	 *
	 * Verifies the Stripe payment and marks the matching order as paid before
	 * redirecting to the order confirmation page.
	 *
	 * @param sessionId Stripe checkout session identifier
	 * @return redirect to order confirmation or payment error page
	 */
	@GetMapping("/payment/success")
	public String paymentSuccess(@RequestParam("session_id") String sessionId) {

		try {

			Session session = paymentService.retrieveSession(sessionId);

			if (!paymentService.isPaymentSuccessful(session)) {

				return "redirect:/order-review?paymentError=true";
			}

			return orderService.markPaymentPaid(sessionId)
					.map(order -> "redirect:/order-confirmation?orderNumber=" + order.getOrderNumber())
					.orElse("redirect:/order-review?paymentError=true");

		} catch (StripeException | IllegalStateException exception) {

			return "redirect:/order-review?paymentError=true";
		}
	}

	/**
	 * Handles a customer returning from Stripe Checkout without completing the
	 * payment process.
	 *
	 * Returning through this URL does not prove that the Stripe payment session has
	 * expired or failed.
	 *
	 * Inventory remains reserved until the payment status is verified by the
	 * application.
	 *
	 * @param orderNumber customer-facing order number
	 * @return redirect to the order review page
	 */
	@GetMapping("/payment/cancel")
	public String paymentCancel(@RequestParam("orderNumber") String orderNumber) {

		return "redirect:/order-review?paymentCancelled=true";
	}

	/**
	 * Represents a customer order cancellation request.
	 *
	 * @param reason   selected cancellation reason
	 * @param comments optional cancellation comments
	 *
	 */
	public record CancellationRequest(String reason, String comments) {
	}

	/**
	 * Cancels an eligible unpaid pickup order belonging to the authenticated
	 * registered customer.
	 *
	 * Returns the actual cancellation and refund status without exposing internal
	 * payment identifiers.
	 *
	 * @param id      customer order identifier
	 * @param request cancellation reason and comments
	 * @return cancellation confirmation or error response
	 *
	 */
	@PostMapping("/customer/api/orders/cancel")
	@ResponseBody
	public ResponseEntity<Map<String, Object>> cancelCustomerOrder(@RequestParam("id") Long id,
			@RequestBody CancellationRequest request) {

		try {

			Order order = orderService.cancelCustomerPickupOrder(id, request.reason(), request.comments());

			// Process any applicable refund after cancellation is saved.
			if (order.getRefundAmount() != null && order.getRefundAmount().signum() > 0) {

				order = orderService.processCustomerCancellationRefund(id);
			}

			return ResponseEntity.ok(Map.of("message", "Order cancelled successfully.", "orderId", order.getId(),
					"orderNumber", order.getOrderNumber(), "status", order.getStatus(), "paymentStatus",
					order.getPaymentStatus(), "refundAmount", order.getRefundAmount(), "refundStatus",
					order.getRefundStatus()));

		} catch (SecurityException ex) {

			return ResponseEntity.status(403).body(Map.of("message", ex.getMessage()));

		} catch (IllegalArgumentException ex) {

			return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));

		} catch (IllegalStateException ex) {

			return ResponseEntity.status(409).body(
					Map.of("message", "Cancellation could not be completed. " + "Please contact customer support."));
		}
	}

	/**
	 * Provides the CSRF token required for authenticated customer API requests.
	 *
	 * @param csrfToken current session CSRF token
	 * @return CSRF header name, parameter name and token
	 *
	 */
	@GetMapping("/customer/api/csrf")
	@ResponseBody
	public Map<String, String> getCustomerCsrfToken(CsrfToken csrfToken) {

		return Map.of("headerName", csrfToken.getHeaderName(), "parameterName", csrfToken.getParameterName(), "token",
				csrfToken.getToken());
	}

	/**
	 * Converts payment information into an owner-facing response without exposing
	 * internal payment tokens.
	 *
	 * @param order customer order
	 * @return restricted payment information
	 */
	private Map<String, Object> toPaymentDetails(Order order) {

		Map<String, Object> result = new java.util.LinkedHashMap<>();

		result.put("id", order.getId());
		result.put("orderNumber", order.getOrderNumber());
		result.put("orderStatus", order.getStatus());
		result.put("paymentMethod", order.getPaymentMethod());
		result.put("paymentStatus", order.getPaymentStatus());
		result.put("subtotal", order.getSubtotal());
		result.put("originalUnitPrice", order.getOriginalUnitPrice());
		result.put("discountPerUnit", order.getDiscountPerUnit());
		result.put("promotionName", order.getAppliedPromotionName());
		result.put("deliveryFee", order.getDeliveryFee());
		result.put("hstAmount", order.getHstAmount());
		result.put("totalAmount", order.getTotalAmount());
		result.put("refundAmount", order.getRefundAmount());
		result.put("refundStatus", order.getRefundStatus());

		return result;
	}

	/**
	 * Retrieves payment records for the Owner.
	 *
	 * @param paymentStatus optional payment status filter
	 * @param paymentMethod optional payment method filter
	 * @return matching payment records
	 */
	@GetMapping("/owner/api/payments")
	@ResponseBody
	public List<Map<String, Object>> getOwnerPayments(@RequestParam(required = false) String paymentStatus,

			@RequestParam(required = false) String paymentMethod) {

		return orderService.getPaymentOrders(paymentStatus, paymentMethod).stream().map(this::toPaymentDetails)
				.toList();
	}

	/**
	 * Retrieves payment summary information.
	 *
	 * @return payment dashboard summary
	 */
	@GetMapping("/owner/api/payments/summary")
	@ResponseBody
	public Map<String, Object> getOwnerPaymentSummary() {

		return orderService.getPaymentSummary();
	}

	/**
	 * Retrieves payment information for one order.
	 *
	 * @param id order identifier
	 * @return payment information or HTTP 404
	 */
	@GetMapping("/owner/api/payments/details")
	@ResponseBody
	public ResponseEntity<Map<String, Object>> getOwnerPaymentDetails(@RequestParam("id") Long id) {

		return orderService.getOrderById(id).map(this::toPaymentDetails).map(ResponseEntity::ok)
				.orElseGet(() -> ResponseEntity.notFound().build());
	}

	/**
	 * Represents payment collected at pickup.
	 *
	 * @param amount collected payment amount
	 */
	public record PickupPaymentRequest(BigDecimal amount) {
	}

	/**
	 * Records payment collected by the Owner at pickup.
	 *
	 * @param id      order identifier
	 * @param request collected payment information
	 * @return updated payment details
	 */
	@PostMapping("/owner/api/payments/record-pickup")
	@ResponseBody
	public ResponseEntity<Map<String, Object>> recordOwnerPickupPayment(@RequestParam("id") Long id,
			@RequestBody PickupPaymentRequest request) {

		try {

			return ResponseEntity.ok(toPaymentDetails(orderService.recordPickupPayment(id, request.amount())));

		} catch (IllegalArgumentException ex) {

			return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
		}
	}

	/**
	 * Refreshes the verified Stripe refund status.
	 *
	 * @param id order identifier
	 * @return updated refund information
	 */
	@PostMapping("/owner/api/payments/refresh-refund")
	@ResponseBody
	public ResponseEntity<Map<String, Object>> refreshOwnerRefund(@RequestParam("id") Long id) {

		try {

			return ResponseEntity.ok(toPaymentDetails(orderService.refreshRefundStatus(id)));

		} catch (IllegalArgumentException ex) {

			return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));

		} catch (IllegalStateException ex) {

			return ResponseEntity.status(409).body(Map.of("message", ex.getMessage()));
		}
	}

	/** Opens the existing payment management template. */
	@GetMapping("/owner/payment-management")
	public String paymentManagementPage() {
		return "owner-payment-management";
	}

	/** Opens the existing payment status template. */
	@GetMapping("/owner/payment-status")
	public String paymentStatusPage() {
		return "owner-payment-status";
	}

	/**
	 * Derives an opaque idempotency token bound to the browser and current login.
	 */
	private String scopedCheckoutToken(jakarta.servlet.http.HttpSession session, String supplied, Principal principal) {
		String nonce;
		synchronized (session) {
			nonce = (String) session.getAttribute("cookiegram.checkout.nonce");
			if (nonce == null) {
				nonce = UUID.randomUUID().toString();
				session.setAttribute("cookiegram.checkout.nonce", nonce);
			}
		}
		try {
			String material = nonce + ":" + (principal == null ? "guest" : principal.getName()) + ":" + supplied;
			byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
					.digest(material.getBytes(java.nio.charset.StandardCharsets.UTF_8));
			return java.util.HexFormat.of().formatHex(digest);
		} catch (java.security.NoSuchAlgorithmException e) {
			throw new IllegalStateException("Checkout token generation failed.", e);
		}
	}

	/** Checks registered ownership or a same-browser guest checkout grant. */
	private boolean canAccessOrder(Order order, Principal principal, jakarta.servlet.http.HttpSession session) {
		if (order.getCustomer() != null)
			return principal != null
					&& orderService.getCustomerOrderById(order.getId(), principal.getName()).isPresent();
		return Boolean.TRUE.equals(session.getAttribute("cookiegram.guest.order." + order.getId()));
	}

	private Order guestOrder(Long id, jakarta.servlet.http.HttpSession session) {
		if (!Boolean.TRUE.equals(session.getAttribute("cookiegram.guest.order." + id)))
			throw new SecurityException("Order unavailable.");
		return orderService.getOrderById(id).filter(o -> o.getCustomer() == null)
				.orElseThrow(() -> new SecurityException("Order unavailable."));
	}

	private Map<String, Object> managementDetails(Order order) {
		Map<String, Object> result = toPaymentDetails(order);
		result.put("orderChangeEligible", orderService.isOrderChangeEligible(order));
		result.put("requiredDate", order.getRequiredDate());
		result.put("requiredTime", order.getRequiredTime());
		result.put("quantity", order.getQuantity());
		result.put("productName", order.getProductName());
		result.put("icingColor", order.getIcingColor());
		result.put("cookieMessage", order.getCookieMessage());
		result.put("firstName", order.getFirstName());
		result.put("lastName", order.getLastName());
		result.put("email", order.getEmail());
		result.put("phone", order.getPhone());
		result.put("giftOrder", order.isGiftOrder());
		result.put("recipientName", order.getRecipientName());
		result.put("recipientPhone", order.getRecipientPhone());
		result.put("giftMessage", order.getGiftMessage());
		result.put("giftInstructions", order.getGiftInstructions());
		result.put("orderMethod", order.getOrderMethod());
		result.put("cancellationReason", order.getCancellationReason());
		result.put("cancellationComments", order.getCancellationComments());
		return result;
	}

	/**
	 * Returns current eligibility and status to the registered owner of an order.
	 */
	@GetMapping("/customer/api/orders/details")
	@ResponseBody
	public ResponseEntity<Map<String, Object>> customerManagementDetails(@RequestParam Long id, Principal p) {
		return orderService.getCustomerOrderById(id, p.getName()).map(this::managementDetails).map(ResponseEntity::ok)
				.orElseGet(() -> ResponseEntity.notFound().build());
	}

	/** Returns current eligibility and status for a guest's same-browser order. */
	@GetMapping("/guest/api/orders/details")
	@ResponseBody
	public ResponseEntity<Map<String, Object>> guestManagementDetails(@RequestParam Long id,
			jakarta.servlet.http.HttpSession session) {
		try {
			return ResponseEntity.ok(managementDetails(guestOrder(id, session)));
		} catch (SecurityException e) {
			return ResponseEntity.status(403).body(Map.of("message", "Order unavailable."));
		}
	}

	/** Supplies CSRF protection for same-browser guest operations. */
	@GetMapping("/guest/api/csrf")
	@ResponseBody
	public Map<String, String> guestCsrf(CsrfToken token) {
		return getCustomerCsrfToken(token);
	}

	/**
	 * Cancels a guest order only from its verified originating checkout session.
	 */
	@PostMapping("/guest/api/orders/cancel")
	@ResponseBody
	public ResponseEntity<Map<String, Object>> cancelGuestOrder(@RequestParam Long id,
			@RequestBody CancellationRequest request, jakarta.servlet.http.HttpSession session) {
		try {
			guestOrder(id, session);
			Order o = orderService.cancelGuestOrder(id, request.reason(), request.comments());
			if (o.getRefundAmount() != null && o.getRefundAmount().signum() > 0)
				o = orderService.processGuestCancellationRefund(id);
			return ResponseEntity.ok(managementDetails(o));
		} catch (SecurityException e) {
			return ResponseEntity.status(403).body(Map.of("message", "Order unavailable."));
		} catch (IllegalArgumentException e) {
			return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
		} catch (IllegalStateException e) {
			return ResponseEntity.status(409)
					.body(Map.of("message", "Cancellation requires payment or inventory review."));
		}
	}

	/** Updates eligible order details and unpaid pickup quantities. */
	@PostMapping("/customer/api/orders/change")
	@ResponseBody
	public ResponseEntity<Map<String, Object>> changeCustomerOrder(@RequestParam Long id,
			@RequestBody OrderService.OrderChangeRequest input) {
		try {
			return ResponseEntity.ok(managementDetails(orderService.changeCustomerOrder(id, input)));
		} catch (SecurityException e) {
			return ResponseEntity.status(403).body(Map.of("message", "Order unavailable."));
		} catch (IllegalArgumentException e) {
			return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
		} catch (IllegalStateException e) {
			return ResponseEntity.status(409).body(Map.of("message", "Order change requires review."));
		}
	}

	/** Updates an eligible same-browser guest order. */
	@PostMapping("/guest/api/orders/change")
	@ResponseBody
	public ResponseEntity<Map<String, Object>> changeGuestOrder(@RequestParam Long id,
			@RequestBody OrderService.OrderChangeRequest input, jakarta.servlet.http.HttpSession session) {
		try {
			guestOrder(id, session);
			return ResponseEntity.ok(managementDetails(orderService.changeGuestOrder(id, input)));
		} catch (SecurityException e) {
			return ResponseEntity.status(403).body(Map.of("message", "Order unavailable."));
		} catch (IllegalArgumentException e) {
			return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
		} catch (IllegalStateException e) {
			return ResponseEntity.status(409).body(Map.of("message", "Order change requires review."));
		}
	}

	/** Resumes a pending refund or retrieves a previously created refund. */
	@PostMapping("/owner/api/payments/process-refund")
	@ResponseBody
	public ResponseEntity<Map<String, Object>> processOwnerRefund(@RequestParam Long id) {
		try {
			return ResponseEntity.ok(toPaymentDetails(orderService.processOwnerCancellationRefund(id)));
		} catch (IllegalArgumentException e) {
			return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
		} catch (IllegalStateException e) {
			return ResponseEntity.status(409).body(Map.of("message", "Refund requires review."));
		}
	}

	/** Refreshes online payment status from Stripe for the Owner. */
	@PostMapping("/owner/api/payments/refresh-payment")
	@ResponseBody
	public ResponseEntity<Map<String, Object>> refreshOwnerPayment(@RequestParam Long id) {
		try {
			return ResponseEntity.ok(toPaymentDetails(orderService.refreshOnlinePayment(id)));
		} catch (IllegalArgumentException e) {
			return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
		} catch (IllegalStateException e) {
			return ResponseEntity.status(409).body(Map.of("message", "Payment requires verification."));
		}
	}

	/** Reads provider balances for the authenticated Owner. */
	@GetMapping("/owner/api/payments/stripe/balance")
	@ResponseBody
	public ResponseEntity<Map<String, Object>> stripeBalance() {
		try {
			return ResponseEntity.ok(paymentService.getStripeBalance());
		} catch (StripeException | IllegalStateException e) {
			return ResponseEntity.status(503).body(Map.of("message", "Stripe balance is unavailable."));
		}
	}

	/** Lists verified provider payouts, without full bank or card data. */
	@GetMapping("/owner/api/payments/stripe/payouts")
	@ResponseBody
	public ResponseEntity<Map<String, Object>> stripePayouts(@RequestParam(required = false) String after) {
		try {
			return ResponseEntity.ok(paymentService.getStripePayouts(after));
		} catch (StripeException | IllegalStateException e) {
			return ResponseEntity.status(503).body(Map.of("message", "Stripe payouts are unavailable."));
		}
	}

	/** Provides a read-only summary of payment status for order-taking staff. */
	@GetMapping("/staff/api/payment-status")
	@ResponseBody
	public java.util.List<Map<String, Object>> staffPaymentStatus() {
		return orderService.getAllOrders().stream().map(o -> {
			Map<String, Object> m = new java.util.LinkedHashMap<>();
			m.put("orderNumber", o.getOrderNumber());
			m.put("paymentStatus", o.getPaymentStatus());
			m.put("refundStatus", o.getRefundStatus());
			return m;
		}).toList();
	}

}
