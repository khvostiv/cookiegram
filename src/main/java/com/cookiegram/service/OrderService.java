package com.cookiegram.service;

import java.util.List;

import java.util.Optional;

import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;
import com.cookiegram.model.Order;
import com.cookiegram.repository.OrderRepository;
import java.time.LocalDate;

import org.springframework.transaction.annotation.Transactional;
import com.cookiegram.model.Product;
import com.cookiegram.repository.ProductRepository;

import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;

/**
 * Provides business logic for CookieGram orders.
 *
 * Handles order retrieval, filtering, checkout validation, payment status
 * updates, reorders, and employee order-status changes. Database access is
 * performed through {@link OrderRepository}.
 */
@Service
public class OrderService {

	private final OrderRepository orderRepository;
	private final PaymentService paymentService;
	private final OrderInventoryService orderInventoryService;
	private final ProductRepository productRepository;

	private static final Set<String> VALID_ICING_COLORS = Set.of("White", "Red", "Blue", "Pink", "Yellow", "Green");

	private static final Set<String> DELIVERY_CITIES = Set.of("Toronto", "Mississauga", "Oakville");

	/**
	 * Creates the order service with its required dependencies.
	 *
	 * @param orderRepository repository for customer orders
	 * @param paymentService service for payment processing
	 * @param orderInventoryService service for inventory reservations
	 * @param productRepository repository for product information
	 */
	public OrderService(
	        OrderRepository orderRepository,
	        PaymentService paymentService,
	        OrderInventoryService orderInventoryService,
	        ProductRepository productRepository) {

	    this.orderRepository = orderRepository;
	    this.paymentService = paymentService;
	    this.orderInventoryService = orderInventoryService;
	    this.productRepository = productRepository;
	}

	/**
	 * Saves an order to the database.
	 *
	 * @param order order to save
	 * @return saved order
	 */
	public Order saveOrder(Order order) {
		return orderRepository.save(order);
	}

	/**
	 * Retrieves all orders from the database.
	 *
	 * @return all saved orders
	 */
	public List<Order> getAllOrders() {
		return orderRepository.findAll();
	}

	/**
	 * Retrieves orders using optional employee filter criteria.
	 *
	 * @param status       order status filter
	 * @param orderMethod  pickup or delivery filter
	 * @param requiredDate required order date filter
	 * @param orderNumber  optional order number search
	 * @return list of matching orders
	 */
	public List<Order> getFilteredOrders(String status, String orderMethod, LocalDate requiredDate,
			String orderNumber) {

		return orderRepository.findFilteredOrders(status, orderMethod, requiredDate, orderNumber);
	}

	/**
	 * Retrieves an order by its database ID.
	 *
	 * @param id order ID
	 * @return matching order, or empty if it does not exist
	 */
	public Optional<Order> getOrderById(Long id) {
		return orderRepository.findById(id);
	}

	/**
	 * Retrieves an order using its customer-facing order number.
	 *
	 * @param orderNumber order number to search for
	 * @return matching order, or empty if it does not exist
	 */
	public Optional<Order> getOrderByOrderNumber(String orderNumber) {
		return orderRepository.findByOrderNumber(orderNumber);
	}

	/**
	 * Retrieves the orders belonging to a customer.
	 *
	 * @param email customer's email address
	 * @return customer's orders ordered by required date
	 */
	public List<Order> getOrdersForCustomer(String email) {
		return orderRepository.findByCustomer_EmailIgnoreCaseOrderByRequiredDateDesc(email);
	}

	/**
	 * Retrieves a specific order only when it belongs to the supplied customer.
	 *
	 * @param id    order ID
	 * @param email customer's email address
	 * @return matching customer order, or empty if not found
	 */
	public Optional<Order> getCustomerOrderById(Long id, String email) {

		return orderRepository.findByIdAndCustomer_EmailIgnoreCase(id, email);
	}

	/**
	 * Creates a new unsaved order using reusable details from a customer's previous
	 * order.
	 *
	 * @param id    ID of the original order
	 * @param email email of the customer who owns the order
	 * @return prepared reorder, or empty if the original order is not found
	 */
	public Optional<Order> prepareReorder(Long id, String email) {

		Optional<Order> originalOrder = orderRepository.findByIdAndCustomer_EmailIgnoreCase(id, email);

		if (originalOrder.isEmpty()) {
			return Optional.empty();
		}

		Order original = originalOrder.get();

		Order reorder = new Order();

		reorder.setProductName(original.getProductName());

		reorder.setIcingColor(original.getIcingColor());

		reorder.setCookieMessage(original.getCookieMessage());

		reorder.setQuantity(original.getQuantity());

		reorder.setCustomer(original.getCustomer());

		return Optional.of(reorder);
	}

	/**
	 * Updates an order to a valid workflow status.
	 *
	 * @param id        ID of the order to update
	 * @param newStatus requested order status
	 * @return updated order
	 * @throws IllegalArgumentException if the order does not exist or the status is
	 *                                  invalid
	 * 
	 */
	public Order updateOrderStatus(Long id, String newStatus) {

		if (newStatus == null || newStatus.isBlank()) {
			throw new IllegalArgumentException("Order status is required.");
		}

		String normalizedStatus = newStatus.trim();

		boolean validStatus = normalizedStatus.equalsIgnoreCase("Pending")
				|| normalizedStatus.equalsIgnoreCase("Preparing") || normalizedStatus.equalsIgnoreCase("Ready")
				|| normalizedStatus.equalsIgnoreCase("Completed");

		if (!validStatus) {
			throw new IllegalArgumentException("Invalid order status.");
		}

		Order order = orderRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Order not found."));

		if (normalizedStatus.equalsIgnoreCase("Pending")) {
			order.setStatus("Pending");

		} else if (normalizedStatus.equalsIgnoreCase("Preparing")) {
			order.setStatus("Preparing");

		} else if (normalizedStatus.equalsIgnoreCase("Ready")) {
			order.setStatus("Ready");

		} else {
			order.setStatus("Completed");
		}

		return orderRepository.save(order);
	}

	/**
	 * Validates and creates an order during checkout.
	 *
	 * Prevents duplicate checkout submissions, validates the selected payment
	 * method, calculates order totals, and generates an order number.
	 *
	 * @param order         order containing the customer's checkout information
	 * @param paymentMethod selected payment method
	 * @param checkoutToken unique token used to prevent duplicate orders
	 * @return saved checkout order
	 * @throws IllegalArgumentException if checkout information or payment
	 *                                  information is invalid
	 */
	@Transactional
	public Order createCheckoutOrder(Order order,
	        String paymentMethod, String checkoutToken) {

		validateCheckoutOrder(order);

		if (checkoutToken == null || checkoutToken.isBlank()) {
			throw new IllegalArgumentException("Checkout token is required.");
		}

		Optional<Order> existingOrder = orderRepository.findByCheckoutToken(checkoutToken);

		// Prevent duplicate orders from double-clicking checkout
		if (existingOrder.isPresent()) {
			return existingOrder.get();
		}

		boolean delivery = order.getOrderMethod() != null && order.getOrderMethod().toLowerCase().contains("delivery");

		if (!"ONLINE_CARD".equalsIgnoreCase(paymentMethod) && !"PAY_AT_PICKUP".equalsIgnoreCase(paymentMethod)) {

			throw new IllegalArgumentException("Please select a valid payment method.");
		}

		// Delivery orders must be paid online
		if (delivery && "PAY_AT_PICKUP".equalsIgnoreCase(paymentMethod)) {

			throw new IllegalArgumentException("GTA delivery requires online payment.");
		}

		if (order.getRequiredTime() == null || order.getRequiredTime().isBlank()) {

			order.setRequiredTime("Not specified");
		}

		order.setCheckoutToken(checkoutToken);

		if ("ONLINE_CARD".equalsIgnoreCase(paymentMethod)) {

			order.setPaymentMethod("Online Card");
			order.setPaymentStatus("Payment Pending");
			order.setStatus("Awaiting Payment");

		} else {

			order.setPaymentMethod("Pay at Pickup");
			order.setPaymentStatus("Payment Pending");
			order.setStatus("Order Placed");
		}

		// Server calculates subtotal, delivery, HST and total
		paymentService.calculateTotals(order);

		Order savedOrder = orderRepository.save(order);

		savedOrder.setOrderNumber(String.format("CG-%04d", 999 + savedOrder.getId()));

		savedOrder = orderRepository.save(savedOrder);

		// Reserve inventory before completing checkout.
		reserveOrderInventory(
		        savedOrder,
		        "PAY_AT_PICKUP".equalsIgnoreCase(paymentMethod));

		return savedOrder;
	}

	/**
	 * Stores the Stripe checkout session ID for an order.
	 *
	 * @param orderId ID of the order
	 * @param stripeSessionId Stripe checkout session identifier
	 * @return updated order
	 * @throws IllegalArgumentException if the order does not exist
	 */
	public Order saveStripeSession(Long orderId, String stripeSessionId) {

		Order order = orderRepository.findById(orderId)
				.orElseThrow(() -> new IllegalArgumentException("Order not found."));

		order.setStripeSessionId(stripeSessionId);

		return orderRepository.save(order);
	}

	/**
	 * Marks an order payment as successful after verified
	 * Stripe payment confirmation.
	 *
	 * Confirms the associated inventory reservation without
	 * deducting inventory a second time.
	 *
	 * Repeated payment confirmations do not reset the
	 * existing order status or deduct additional inventory.
	 *
	 * @param stripeSessionId Stripe checkout session identifier
	 * @return updated paid order, or empty if no matching
	 *         order exists
	 */
	@Transactional
	public Optional<Order> markPaymentPaid(String stripeSessionId) {
	
	    Optional<Order> existing =
	            orderRepository.findByStripeSessionId(stripeSessionId);
	
	    if (existing.isEmpty()) {
	        return Optional.empty();
	    }
	
	    Order order = orderRepository
	            .findByIdForUpdate(existing.get().getId())
	            .orElseThrow(() -> new IllegalStateException(
	                    "Order not found."));
	
	    // Prevent duplicate payment processing.
	    if ("Paid".equalsIgnoreCase(order.getPaymentStatus())) {
	        return Optional.of(order);
	    }
	
	    // Confirm inventory without deducting stock again.
	    orderInventoryService.confirmStock(order.getId());
	
	    order.setPaymentStatus("Paid");
	    order.setStatus("Order Placed");
	
	    return Optional.of(orderRepository.save(order));
	}

	/**
	 * Marks an incomplete payment as cancelled.
	 *
	 * An order that has already been successfully paid is not cancelled.
	 *
	 * @param orderNumber customer-facing order number
	 * @return updated order, or empty if the order does not exist
	 */
	public Optional<Order> cancelPayment(String orderNumber) {

		Optional<Order> existing = orderRepository.findByOrderNumber(orderNumber);

		if (existing.isEmpty()) {
			return Optional.empty();
		}

		Order order = existing.get();

		// Never cancel an already successful payment
		if ("Paid".equalsIgnoreCase(order.getPaymentStatus())) {

			return Optional.of(order);
		}

		order.setPaymentStatus("Payment Cancelled");
		order.setStatus("Payment Cancelled");

		return Optional.of(orderRepository.save(order));
	}

	/**
	 * Creates and saves an order for a guest customer.
	 *
	 * @param order guest order information
	 * @return saved guest order with its generated order number
	 */

	@Transactional
	public Order createGuestOrder(Order order) {

		order.setStatus("Order Placed");
		order.setRequiredTime("Not specified");

		// Calculate prices using database values
		paymentService.calculateTotals(order);

		Order savedOrder = orderRepository.save(order);

		savedOrder.setOrderNumber(String.format("CG-%04d", 999 + savedOrder.getId()));

		savedOrder = orderRepository.save(savedOrder);

		reserveOrderInventory(savedOrder, true);

		return savedOrder;
	}

	/**
	 * Validates checkout information before an order is saved.
	 *
	 * Checks customization, quantity, order method, required date and time,
	 * customer contact information, delivery details, and gift information.
	 *
	 * @param order order to validate
	 * @throws IllegalArgumentException if any required checkout information is
	 *                                  invalid
	 */
	private void validateCheckoutOrder(Order order) {

		if (order == null) {
			throw new IllegalArgumentException("Order information is required.");
		}

		if (!VALID_ICING_COLORS.contains(order.getIcingColor())) {
			throw new IllegalArgumentException("Please select a valid icing colour.");
		}

		if (order.getCookieMessage() == null || order.getCookieMessage().isBlank()
				|| order.getCookieMessage().length() > 40) {

			throw new IllegalArgumentException("Cookie message must be between 1 and 40 characters.");
		}

		if (order.getQuantity() < 1 || order.getQuantity() > 12) {

			throw new IllegalArgumentException("Quantity must be between 1 and 12.");
		}

		boolean pickup = "Pickup".equalsIgnoreCase(order.getOrderMethod());

		boolean delivery = "GTA Delivery".equalsIgnoreCase(order.getOrderMethod());

		if (!pickup && !delivery) {
			throw new IllegalArgumentException("Please select Pickup or GTA Delivery.");
		}

		if (order.getRequiredDate() == null) {
			throw new IllegalArgumentException("Required date is missing.");
		}

		if (order.getRequiredTime() == null || !order.getRequiredTime().matches("\\d{2}:\\d{2}")) {

			throw new IllegalArgumentException("Please select a valid required time.");
		}

		LocalTime time;

		try {
			time = LocalTime.parse(order.getRequiredTime());
		} catch (Exception exception) {
			throw new IllegalArgumentException("Please select a valid required time.");
		}

		if (time.isBefore(LocalTime.of(9, 0)) || time.isAfter(LocalTime.of(18, 0))
				|| (time.getMinute() != 0 && time.getMinute() != 30)) {

			throw new IllegalArgumentException("Order time must be between 9 AM and 6 PM in 30-minute intervals.");
		}

		LocalDateTime requestedDateTime = LocalDateTime.of(order.getRequiredDate(), time);

		if (requestedDateTime.isBefore(LocalDateTime.now().plusHours(2))) {

			throw new IllegalArgumentException("Orders require at least 2 hours of preparation.");
		}

		if (order.getFirstName() == null || order.getFirstName().isBlank() || order.getLastName() == null
				|| order.getLastName().isBlank()) {

			throw new IllegalArgumentException("Customer name is required.");
		}

		if (order.getEmail() == null || !order.getEmail().matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {

			throw new IllegalArgumentException("Please enter a valid email address.");
		}

		String customerPhone = order.getPhone() == null ? "" : order.getPhone().replaceAll("\\D", "");

		if (customerPhone.length() != 10) {
			throw new IllegalArgumentException("Please enter a valid 10-digit phone number.");
		}

		if (delivery) {

			if (order.getDeliveryStreet() == null || order.getDeliveryStreet().isBlank()) {

				throw new IllegalArgumentException("Delivery street address is required.");
			}

			if (!DELIVERY_CITIES.contains(order.getDeliveryCity())) {

				throw new IllegalArgumentException("Delivery city is not supported.");
			}

			if (!"Ontario".equalsIgnoreCase(order.getDeliveryProvince())) {

				throw new IllegalArgumentException("Delivery must be within Ontario.");
			}

			if (order.getDeliveryPostalCode() == null || order.getDeliveryPostalCode().isBlank()) {

				throw new IllegalArgumentException("Delivery postal code is required.");
			}
		}

		if (order.isGiftOrder()) {

			if (order.getRecipientName() == null || order.getRecipientName().isBlank()) {

				throw new IllegalArgumentException("Gift recipient name is required.");
			}

			if (delivery) {

				String recipientPhone = order.getRecipientPhone() == null ? ""
						: order.getRecipientPhone().replaceAll("\\D", "");

				if (recipientPhone.length() != 10) {
					throw new IllegalArgumentException("Please enter a valid 10-digit recipient phone number.");
				}
			}

			if (order.getGiftMessage() != null && order.getGiftMessage().length() > 250) {

				throw new IllegalArgumentException("Gift message must be 250 characters or fewer.");
			}

			if (order.getGiftInstructions() != null && order.getGiftInstructions().length() > 250) {

				throw new IllegalArgumentException("Gift instructions must be 250 characters or fewer.");
			}
		}
	}
	

	/**
	 * Reserves inventory for a newly created customer order.
	 *
	 * @param order the saved customer order
	 * @param confirmImmediately whether the reservation should
	 *        be confirmed immediately
	 * @throws IllegalArgumentException if the product or
	 *         required inventory is unavailable
	 */
	private void reserveOrderInventory(
	        Order order, boolean confirmImmediately) {
	
	    Product product = productRepository
	            .findByNameIgnoreCase(order.getProductName())
	            .filter(p -> !p.isArchived())
	            .orElseThrow(() -> new IllegalArgumentException(
	                    "Ordered product is unavailable."));
	
	    orderInventoryService.reserveStock(
	            order.getId(),
	            product.getId(),
	            order.getQuantity());
	
	    if (confirmImmediately) {
	
	        orderInventoryService.confirmStock(order.getId());
	    }
	}
	

/**
 * Verifies the Stripe payment session before releasing
 * inventory associated with an expired checkout.
 *
 * Paid orders and open payment sessions retain their
 * inventory allocations.
 *
 * @param orderId the customer order identifier
 * @return true if the expired order was cancelled
 * @throws StripeException if Stripe verification fails
 * @throws IllegalArgumentException if the order is not found
 */
@Transactional
public boolean releaseExpiredPayment(Long orderId)
        throws StripeException {

    Order order = orderRepository
            .findByIdForUpdate(orderId)
            .orElseThrow(() -> new IllegalArgumentException(
                    "Order not found."));

    if ("Paid".equalsIgnoreCase(order.getPaymentStatus())) {
        return false;
    }

    String sessionId = order.getStripeSessionId();

    if (sessionId == null || sessionId.isBlank()) {
        return false;
    }

    Session session = paymentService.retrieveSession(sessionId);

    if (!"expired".equalsIgnoreCase(session.getStatus())
            || !"unpaid".equalsIgnoreCase(
                    session.getPaymentStatus())) {

        return false;
    }

    orderInventoryService.releaseReservedStock(orderId);

    order.setPaymentStatus("Payment Cancelled");
    order.setStatus("Payment Cancelled");

    orderRepository.save(order);

    return true;
}


}
