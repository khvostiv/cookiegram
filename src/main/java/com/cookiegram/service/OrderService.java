package com.cookiegram.service;

import java.util.List;

import java.util.Optional;

import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;
import com.cookiegram.model.Order;
import com.cookiegram.repository.OrderRepository;

@Service
public class OrderService {

	private final OrderRepository orderRepository;
	private final PaymentService paymentService;
	
	private static final Set<String> VALID_ICING_COLORS =
		    Set.of("White", "Red", "Blue", "Pink", "Yellow", "Green");

	private static final Set<String> DELIVERY_CITIES =
		    Set.of("Toronto", "Mississauga", "Oakville");

	public OrderService(
	        OrderRepository orderRepository,
	        PaymentService paymentService) {

	    this.orderRepository = orderRepository;
	    this.paymentService = paymentService;
	}

    public Order saveOrder(Order order) {
        return orderRepository.save(order);
    }

    public List<Order> getAllOrders() {
        return orderRepository.findAll();
    }

    public Optional<Order> getOrderById(Long id) {
        return orderRepository.findById(id);
    }

    public Optional<Order> getOrderByOrderNumber(String orderNumber) {
        return orderRepository.findByOrderNumber(orderNumber);
    }
    
    public List<Order> getOrdersForCustomer(String email) {
        return orderRepository
            .findByCustomer_EmailIgnoreCaseOrderByRequiredDateDesc(email);
    }

    public Optional<Order> getCustomerOrderById(
            Long id,
            String email) {

        return orderRepository
            .findByIdAndCustomer_EmailIgnoreCase(id, email);
    }
    
    public Optional<Order> prepareReorder(
            Long id,
            String email) {

        Optional<Order> originalOrder =
            orderRepository
                .findByIdAndCustomer_EmailIgnoreCase(
                    id,
                    email
                );

        if (originalOrder.isEmpty()) {
            return Optional.empty();
        }

        Order original = originalOrder.get();

        Order reorder = new Order();

        reorder.setProductName(
            original.getProductName()
        );

        reorder.setIcingColor(
            original.getIcingColor()
        );

        reorder.setCookieMessage(
            original.getCookieMessage()
        );

        reorder.setQuantity(
            original.getQuantity()
        );

        reorder.setCustomer(
            original.getCustomer()
        );

        return Optional.of(reorder);
    }

    public Order updateOrderStatus(Long id, String newStatus) {

        Optional<Order> existingOrder = orderRepository.findById(id);

        if (existingOrder.isPresent()) {

            Order order = existingOrder.get();

            order.setStatus(newStatus);

            return orderRepository.save(order);
        }

        return null;
    }
    
    public Order createCheckoutOrder(
            Order order,
            String paymentMethod,
            String checkoutToken) {
    	
    	validateCheckoutOrder(order);

        if (checkoutToken == null || checkoutToken.isBlank()) {
            throw new IllegalArgumentException(
                "Checkout token is required."
            );
        }

        Optional<Order> existingOrder =
            orderRepository.findByCheckoutToken(checkoutToken);

        // Prevent duplicate orders from double-clicking checkout
        if (existingOrder.isPresent()) {
            return existingOrder.get();
        }

        boolean delivery =
            order.getOrderMethod() != null &&
            order.getOrderMethod()
                .toLowerCase()
                .contains("delivery");

        if (!"ONLINE_CARD".equalsIgnoreCase(paymentMethod)
                && !"PAY_AT_PICKUP".equalsIgnoreCase(paymentMethod)) {

            throw new IllegalArgumentException(
                "Please select a valid payment method."
            );
        }

        // Delivery orders must be paid online
        if (delivery) {

            String recipientPhone =
                order.getRecipientPhone() == null
                    ? ""
                    : order.getRecipientPhone().replaceAll("\\D", "");

            if (recipientPhone.length() != 10) {
                throw new IllegalArgumentException(
                    "Please enter a valid 10-digit recipient phone number."
                );
            }
        }

        order.setProductName(
            "Chocolate Chip Cookie Pizza"
        );

        if (order.getRequiredTime() == null ||
                order.getRequiredTime().isBlank()) {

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

        Order savedOrder =
            orderRepository.save(order);

        savedOrder.setOrderNumber(
            String.format(
                "CG-%04d",
                999 + savedOrder.getId()
            )
        );

        return orderRepository.save(savedOrder);
    }


    public Order saveStripeSession(
            Long orderId,
            String stripeSessionId) {

        Order order = orderRepository
            .findById(orderId)
            .orElseThrow(() ->
                new IllegalArgumentException(
                    "Order not found."
                )
            );

        order.setStripeSessionId(stripeSessionId);

        return orderRepository.save(order);
    }


    public Optional<Order> markPaymentPaid(
            String stripeSessionId) {

        Optional<Order> existing =
            orderRepository.findByStripeSessionId(
                stripeSessionId
            );

        if (existing.isEmpty()) {
            return Optional.empty();
        }

        Order order = existing.get();

        order.setPaymentStatus("Paid");
        order.setStatus("Order Placed");

        return Optional.of(
            orderRepository.save(order)
        );
    }


    public Optional<Order> cancelPayment(
            String orderNumber) {

        Optional<Order> existing =
            orderRepository.findByOrderNumber(
                orderNumber
            );

        if (existing.isEmpty()) {
            return Optional.empty();
        }

        Order order = existing.get();

        // Never cancel an already successful payment
        if ("Paid".equalsIgnoreCase(
                order.getPaymentStatus())) {

            return Optional.of(order);
        }

        order.setPaymentStatus("Payment Cancelled");
        order.setStatus("Payment Cancelled");

        return Optional.of(
            orderRepository.save(order)
        );
    }

    public Order createGuestOrder(Order order) {

        order.setProductName("Chocolate Chip Cookie Pizza");
        order.setStatus("Order Placed");
        order.setRequiredTime("Not specified");

        order.setUnitPrice(new java.math.BigDecimal("24.99"));

        if (order.getOrderMethod() != null
                && order.getOrderMethod().toLowerCase().contains("delivery")) {

            order.setDeliveryFee(new java.math.BigDecimal("10.00"));

        } else {

            order.setDeliveryFee(java.math.BigDecimal.ZERO);
        }

        Order savedOrder = orderRepository.save(order);

        savedOrder.setOrderNumber(
            String.format("CG-%04d", 999 + savedOrder.getId())
        );

        return orderRepository.save(savedOrder);
    }
    
    private void validateCheckoutOrder(Order order) {

        if (order == null) {
            throw new IllegalArgumentException(
                "Order information is required."
            );
        }

        if (!VALID_ICING_COLORS.contains(order.getIcingColor())) {
            throw new IllegalArgumentException(
                "Please select a valid icing colour."
            );
        }

        if (order.getCookieMessage() == null ||
                order.getCookieMessage().isBlank() ||
                order.getCookieMessage().length() > 40) {

            throw new IllegalArgumentException(
                "Cookie message must be between 1 and 40 characters."
            );
        }

        if (order.getQuantity() < 1 ||
                order.getQuantity() > 12) {

            throw new IllegalArgumentException(
                "Quantity must be between 1 and 12."
            );
        }

        boolean pickup =
            "Pickup".equalsIgnoreCase(order.getOrderMethod());

        boolean delivery =
            "GTA Delivery".equalsIgnoreCase(order.getOrderMethod());

        if (!pickup && !delivery) {
            throw new IllegalArgumentException(
                "Please select Pickup or GTA Delivery."
            );
        }

        if (order.getRequiredDate() == null) {
            throw new IllegalArgumentException(
                "Required date is missing."
            );
        }

        if (order.getRequiredTime() == null ||
                !order.getRequiredTime().matches("\\d{2}:\\d{2}")) {

            throw new IllegalArgumentException(
                "Please select a valid required time."
            );
        }

        LocalTime time;

        try {
            time = LocalTime.parse(order.getRequiredTime());
        } catch (Exception exception) {
            throw new IllegalArgumentException(
                "Please select a valid required time."
            );
        }

        if (time.isBefore(LocalTime.of(9, 0)) ||
                time.isAfter(LocalTime.of(18, 0)) ||
                (time.getMinute() != 0 &&
                 time.getMinute() != 30)) {

            throw new IllegalArgumentException(
                "Order time must be between 9 AM and 6 PM in 30-minute intervals."
            );
        }

        LocalDateTime requestedDateTime =
            LocalDateTime.of(
                order.getRequiredDate(),
                time
            );

        if (requestedDateTime.isBefore(
                LocalDateTime.now().plusHours(2))) {

            throw new IllegalArgumentException(
                "Orders require at least 2 hours of preparation."
            );
        }

        if (order.getFirstName() == null ||
                order.getFirstName().isBlank() ||
                order.getLastName() == null ||
                order.getLastName().isBlank()) {

            throw new IllegalArgumentException(
                "Customer name is required."
            );
        }

        if (order.getEmail() == null ||
                !order.getEmail().matches(
                    "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {

            throw new IllegalArgumentException(
                "Please enter a valid email address."
            );
        }

        String customerPhone =
            order.getPhone() == null
                ? ""
                : order.getPhone().replaceAll("\\D", "");

        if (customerPhone.length() != 10) {
            throw new IllegalArgumentException(
                "Please enter a valid 10-digit phone number."
            );
        }

        if (delivery) {

            if (order.getDeliveryStreet() == null ||
                    order.getDeliveryStreet().isBlank()) {

                throw new IllegalArgumentException(
                    "Delivery street address is required."
                );
            }

            if (!DELIVERY_CITIES.contains(
                    order.getDeliveryCity())) {

                throw new IllegalArgumentException(
                    "Delivery city is not supported."
                );
            }

            if (!"Ontario".equalsIgnoreCase(
                    order.getDeliveryProvince())) {

                throw new IllegalArgumentException(
                    "Delivery must be within Ontario."
                );
            }

            if (order.getDeliveryPostalCode() == null ||
                    order.getDeliveryPostalCode().isBlank()) {

                throw new IllegalArgumentException(
                    "Delivery postal code is required."
                );
            }
        }

        if (order.isGiftOrder()) {

            if (order.getRecipientName() == null ||
                    order.getRecipientName().isBlank()) {

                throw new IllegalArgumentException(
                    "Gift recipient name is required."
                );
            }

            if (delivery &&
                    (order.getRecipientPhone() == null ||
                     order.getRecipientPhone().isBlank())) {

                throw new IllegalArgumentException(
                    "Recipient phone is required for gift delivery."
                );
            }

            if (order.getGiftMessage() != null &&
                    order.getGiftMessage().length() > 250) {

                throw new IllegalArgumentException(
                    "Gift message must be 250 characters or fewer."
                );
            }

            if (order.getGiftInstructions() != null &&
                    order.getGiftInstructions().length() > 250) {

                throw new IllegalArgumentException(
                    "Gift instructions must be 250 characters or fewer."
                );
            }
        }
    }
}
