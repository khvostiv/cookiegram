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

@Controller
public class OrderController {

	private final OrderService orderService;
	private final CustomerService customerService;
	private final PaymentService paymentService;

	public OrderController(
	        OrderService orderService,
	        CustomerService customerService,
	        PaymentService paymentService) {

	    this.orderService = orderService;
	    this.customerService = customerService;
	    this.paymentService = paymentService;
	}

	@GetMapping("/payment")
	public String paymentPage() {
		return "payment";
	}

	@GetMapping("/gift-recipient")
	public String giftRecipientPage() {
		return "gift-recipient";
	}

	@GetMapping("/order-confirmation")
	public String orderConfirmationPage(@RequestParam("orderNumber") String orderNumber, Model model) {

		return orderService.getOrderByOrderNumber(orderNumber).map(order -> {
			model.addAttribute("order", order);
			return "order-confirmation";
		}).orElse("redirect:/");
	}

	@GetMapping("/owner")
	public String ownerDashboard(Model model) {

		model.addAttribute("orders", orderService.getAllOrders());

		return "owner";
	}

	@GetMapping("/owner/order")
	public String ownerOrder(@RequestParam("id") Long id, Model model) {

		return orderService.getOrderById(id).map(order -> {
			model.addAttribute("order", order);
			return "owner-order";
		}).orElse("redirect:/owner");
	}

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
	 * @param id order ID
	 * @param orderStatus requested status
	 * @param redirectAttributes stores success or error messages
	 * @return redirect to the order details or status page
	 */
	@PostMapping("/owner/order/status")
	public String updateOwnerOrderStatus(
	        @RequestParam("id") Long id,
	        @RequestParam("orderStatus") String orderStatus,
	        RedirectAttributes redirectAttributes) {

	    try {

	        orderService.updateOrderStatus(id, orderStatus);

	        redirectAttributes.addFlashAttribute(
	            "successMessage",
	            "Order status updated successfully."
	        );

	        return "redirect:/owner/order?id=" + id;

	    } catch (IllegalArgumentException ex) {

	        redirectAttributes.addFlashAttribute(
	            "errorMessage",
	            ex.getMessage()
	        );

	        return "redirect:/owner/order/status?id=" + id;
	    }
	}

	/**
	 * Displays Baker orders using optional database-backed filters.
	 *
	 * @param status order status filter
	 * @param orderMethod pickup or delivery filter
	 * @param requiredDate required order date filter
	 * @param orderNumber optional order number search
	 * @param model Spring MVC model
	 * @return Baker dashboard page
	 */
	@GetMapping("/baker")
	public String bakerDashboard(
	        @RequestParam(
	            value = "status",
	            defaultValue = ""
	        ) String status,

	        @RequestParam(
	            value = "orderMethod",
	            defaultValue = ""
	        ) String orderMethod,

	        @RequestParam(
	            value = "requiredDate",
	            required = false
	        ) LocalDate requiredDate,

	        @RequestParam(
	            value = "orderNumber",
	            defaultValue = ""
	        ) String orderNumber,

	        Model model) {

	    List<Order> orders =
	        orderService.getFilteredOrders(
	            status,
	            orderMethod,
	            requiredDate,
	            orderNumber
	        );

	    model.addAttribute("orders", orders);
	    model.addAttribute("today", LocalDate.now());

	    // Keep selected filters visible after search
	    model.addAttribute("selectedStatus", status);
	    model.addAttribute("selectedOrderMethod", orderMethod);
	    model.addAttribute("selectedDate", requiredDate);
	    model.addAttribute("searchedOrderNumber", orderNumber);

	    return "baker";
	}

	@GetMapping("/baker/order")
	public String bakerOrder(@RequestParam("id") Long id, Model model) {

		return orderService.getOrderById(id).map(order -> {
			model.addAttribute("order", order);
			return "baker-order";
		}).orElse("redirect:/baker");
	}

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
	 * @param id order ID
	 * @param orderStatus requested status
	 * @param redirectAttributes stores success or error messages
	 * @return redirect to the order details or status page
	 */
	@PostMapping("/baker/order/status")
	public String updateBakerOrderStatus(
	        @RequestParam("id") Long id,
	        @RequestParam("orderStatus") String orderStatus,
	        RedirectAttributes redirectAttributes) {

	    try {

	        orderService.updateOrderStatus(id, orderStatus);

	        redirectAttributes.addFlashAttribute(
	            "successMessage",
	            "Order status updated successfully."
	        );

	        return "redirect:/baker/order?id=" + id;

	    } catch (IllegalArgumentException ex) {

	        redirectAttributes.addFlashAttribute(
	            "errorMessage",
	            ex.getMessage()
	        );

	        return "redirect:/baker/order/status?id=" + id;
	    }
	}

	@PostMapping("/guest/order")
	public String submitGuestOrder(
	        @RequestParam("icingColor") String icingColor,
	        @RequestParam("cookieMessage") String cookieMessage,
	        @RequestParam("quantity") int quantity,
	        @RequestParam("orderMethod") String orderMethod,
	        @RequestParam("requiredDate") String requiredDate,

	        @RequestParam(
	            value = "requiredTime",
	            defaultValue = "Not specified"
	        ) String requiredTime,

	        @RequestParam("firstName") String firstName,
	        @RequestParam("lastName") String lastName,
	        @RequestParam("email") String email,
	        @RequestParam("phone") String phone,

	        @RequestParam(
	            value = "paymentMethod",
	            defaultValue = "PAY_AT_PICKUP"
	        ) String paymentMethod,

	        @RequestParam(
	            value = "checkoutToken",
	            defaultValue = ""
	        ) String checkoutToken,

	        @RequestParam(
	            value = "deliveryStreet",
	            defaultValue = ""
	        ) String deliveryStreet,

	        @RequestParam(
	            value = "deliveryUnit",
	            defaultValue = ""
	        ) String deliveryUnit,

	        @RequestParam(
	            value = "deliveryCity",
	            defaultValue = ""
	        ) String deliveryCity,

	        @RequestParam(
	            value = "deliveryProvince",
	            defaultValue = ""
	        ) String deliveryProvince,

	        @RequestParam(
	            value = "deliveryPostalCode",
	            defaultValue = ""
	        ) String deliveryPostalCode,

	        @RequestParam(
	            value = "giftOrder",
	            defaultValue = "false"
	        ) boolean giftOrder,

	        @RequestParam(
	            value = "recipientName",
	            defaultValue = ""
	        ) String recipientName,

	        @RequestParam(
	            value = "recipientPhone",
	            defaultValue = ""
	        ) String recipientPhone,

	        @RequestParam(
	            value = "giftMessage",
	            defaultValue = ""
	        ) String giftMessage,

	        @RequestParam(
	            value = "giftInstructions",
	            defaultValue = ""
	        ) String giftInstructions,

	        Principal principal) {

	    Order order = new Order();

	    order.setIcingColor(icingColor);
	    order.setCookieMessage(cookieMessage);
	    order.setQuantity(quantity);

	    order.setOrderMethod(orderMethod);
	    try {

	        order.setRequiredDate(
	            LocalDate.parse(requiredDate)
	        );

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
	        customerService
	            .findByEmail(principal.getName())
	            .ifPresent(order::setCustomer);
	    }

	    if (checkoutToken == null ||
	            checkoutToken.isBlank()) {

	        checkoutToken = UUID.randomUUID().toString();
	    }

	    Order savedOrder;

	    try {

	        savedOrder =
	            orderService.createCheckoutOrder(
	                order,
	                paymentMethod,
	                checkoutToken
	            );

	    } catch (IllegalArgumentException exception) {
	        return "redirect:/order-review?validationError=true";
	    }

	    // Pay at Pickup finishes immediately
	    if ("PAY_AT_PICKUP".equalsIgnoreCase(
	            paymentMethod)) {

	        return "redirect:/order-confirmation?orderNumber="
	            + savedOrder.getOrderNumber();
	    }

	    // Online Card goes to Stripe Checkout
	    try {

	        Session session =
	            paymentService.createCheckoutSession(
	                savedOrder
	            );

	        orderService.saveStripeSession(
	            savedOrder.getId(),
	            session.getId()
	        );

	        return "redirect:" + session.getUrl();

	    } catch (StripeException |
	             IllegalStateException exception) {

	        orderService.cancelPayment(
	            savedOrder.getOrderNumber()
	        );

	        return "redirect:/order-review?paymentError=true";
	    }
	}
	
	@GetMapping("/payment/success")
	public String paymentSuccess(
	        @RequestParam("session_id") String sessionId) {

	    try {

	        Session session =
	            paymentService.retrieveSession(sessionId);

	        if (!paymentService
	                .isPaymentSuccessful(session)) {

	            return "redirect:/order-review?paymentError=true";
	        }

	        return orderService
	            .markPaymentPaid(sessionId)
	            .map(order ->
	                "redirect:/order-confirmation?orderNumber="
	                + order.getOrderNumber()
	            )
	            .orElse(
	                "redirect:/order-review?paymentError=true"
	            );

	    } catch (StripeException |
	             IllegalStateException exception) {

	        return "redirect:/order-review?paymentError=true";
	    }
	}


	@GetMapping("/payment/cancel")
	public String paymentCancel(
	        @RequestParam("orderNumber") String orderNumber) {

	    orderService.cancelPayment(orderNumber);

	    return "redirect:/order-review?paymentCancelled=true";
	}
}
