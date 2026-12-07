package com.cookiegram.service;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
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
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import com.cookiegram.model.OrderStatusHistory;
import com.cookiegram.repository.OrderStatusHistoryRepository;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.Instant;
import java.math.BigDecimal;
import com.stripe.model.Refund;
import java.util.Map;
import java.util.LinkedHashMap;
@Service
public class OrderService {
    private final OrderRepository orderRepository;
    private final PaymentService paymentService;
    private final OrderInventoryService orderInventoryService;
    private final ProductRepository productRepository;
    private final BusinessSettingsService businessSettingsService;
    private final OrderStatusHistoryRepository statusHistoryRepository;
    private static final Set<String> VALID_ICING_COLORS = Set.of(
            "White", "Red", "Blue", "Pink", "Yellow", "Green");
    private static final ZoneId BUSINESS_ZONE =
            ZoneId.of("America/Toronto");
    private static final int ORDER_CHANGE_NOTICE_HOURS = 24;
    private static final Set<String> VALID_CANCELLATION_REASONS = Set.of(
            "Ordered by mistake",
            "Changed my mind",
            "Order is too expensive",
            "Found a better alternative",
            "Change in plans",
            "Incorrect order details",
            "Other");
    public OrderService(
            OrderRepository orderRepository,
            PaymentService paymentService,
            OrderInventoryService orderInventoryService,
            ProductRepository productRepository,
            BusinessSettingsService businessSettingsService,
            OrderStatusHistoryRepository statusHistoryRepository) {
        this.orderRepository = orderRepository;
        this.paymentService = paymentService;
        this.orderInventoryService = orderInventoryService;
        this.productRepository = productRepository;
        this.businessSettingsService = businessSettingsService;
        this.statusHistoryRepository = statusHistoryRepository;
    }
    public Order saveOrder(Order order) {
        return orderRepository.save(order);
    }
    public List<Order> getAllOrders() {
        return orderRepository.findAll();
    }
    public List<Order> getFilteredOrders(
            String status,
            String orderMethod,
            LocalDate requiredDate,
            String orderNumber) {
        return orderRepository.findFilteredOrders(
                status,
                orderMethod,
                requiredDate,
                orderNumber);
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
        return orderRepository.findByIdAndCustomer_EmailIgnoreCase(
                id, email);
    }
    public Optional<Order> prepareReorder(Long id, String email) {
        Optional<Order> originalOrder =
                orderRepository.findByIdAndCustomer_EmailIgnoreCase(
                        id, email);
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
    @Transactional
    public Order updateOrderStatus(Long id, String newStatus) {
        if (newStatus == null || newStatus.isBlank()) {
            throw new IllegalArgumentException(
                    "Order status is required.");
        }
        String normalizedStatus = newStatus.trim();
        String updatedStatus;
        if ("Pending".equalsIgnoreCase(normalizedStatus)
                || "Order Placed".equalsIgnoreCase(normalizedStatus)) {
            updatedStatus = "Order Placed";
        } else if ("Preparing".equalsIgnoreCase(normalizedStatus)) {
            updatedStatus = "Preparing";
        } else if ("Ready".equalsIgnoreCase(normalizedStatus)) {
            updatedStatus = "Ready";
        } else if ("Completed".equalsIgnoreCase(normalizedStatus)) {
            updatedStatus = "Completed";
        } else {
            throw new IllegalArgumentException(
                    "Invalid order status.");
        }
        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Order not found."));
        String previousStatus = order.getStatus();
        if ("GTA Delivery".equalsIgnoreCase(order.getOrderMethod())) {
            if ("Completed".equalsIgnoreCase(updatedStatus)) {
                throw new IllegalArgumentException(
                        "Delivery orders must be completed "
                        + "through the delivery workflow.");
            }
            if ("Out for Delivery".equalsIgnoreCase(previousStatus)
                    || "Delivery Unsuccessful"
                            .equalsIgnoreCase(previousStatus)) {
                throw new IllegalArgumentException(
                        "This order is already in the delivery workflow.");
            }
        }
        if ("Cancelled".equalsIgnoreCase(previousStatus)
                || "Payment Cancelled".equalsIgnoreCase(previousStatus)
                || "Payment Cancelled"
                        .equalsIgnoreCase(order.getPaymentStatus())) {
            throw new IllegalArgumentException(
                    "Cancelled orders cannot be updated.");
        }
        if ("Online Card".equalsIgnoreCase(order.getPaymentMethod())
                && !"Paid".equalsIgnoreCase(order.getPaymentStatus())) {
            throw new IllegalArgumentException(
                    "Online payment must be completed first.");
        }
        if (updatedStatus.equalsIgnoreCase(previousStatus)) {
            return order;
        }
        if ("Completed".equalsIgnoreCase(previousStatus)) {
            throw new IllegalArgumentException(
                    "Completed orders cannot be modified.");
        }
        if (("Preparing".equalsIgnoreCase(previousStatus)
                || "Ready".equalsIgnoreCase(previousStatus))
                && "Order Placed".equalsIgnoreCase(updatedStatus)) {
            throw new IllegalArgumentException(
                    "An order that has entered preparation "
                    + "cannot return to Order Placed.");
        }
        order.setStatus(updatedStatus);
        Order savedOrder = orderRepository.save(order);
        recordStatusHistory(
                savedOrder,
                previousStatus,
                updatedStatus,
                "Order status updated");
        return savedOrder;
    }
    @Transactional
    public Order createCheckoutOrder(
            Order order,
            String paymentMethod,
            String checkoutToken) {
        validateCheckoutOrder(order);
        if (checkoutToken == null || checkoutToken.isBlank()) {
            throw new IllegalArgumentException(
                    "Checkout token is required.");
        }
        Optional<Order> existingOrder =
                orderRepository.findByCheckoutToken(checkoutToken);
        if (existingOrder.isPresent()) {
            return existingOrder.get();
        }
        businessSettingsService.validateNewOrder(
                order.getRequiredDate(),
                LocalTime.parse(order.getRequiredTime()),
                order.getOrderMethod());
        boolean delivery = order.getOrderMethod() != null
                && order.getOrderMethod().toLowerCase()
                        .contains("delivery");
        if (!"ONLINE_CARD".equalsIgnoreCase(paymentMethod)
                && !"PAY_AT_PICKUP".equalsIgnoreCase(paymentMethod)) {
            throw new IllegalArgumentException(
                    "Please select a valid payment method.");
        }
        if (delivery
                && "PAY_AT_PICKUP".equalsIgnoreCase(paymentMethod)) {
            throw new IllegalArgumentException(
                    "GTA delivery requires online payment.");
        }
        if (order.getRequiredTime() == null
                || order.getRequiredTime().isBlank()) {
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
        paymentService.calculateTotals(order);
        if ("ONLINE_CARD".equalsIgnoreCase(paymentMethod)
                && (order.getTotalAmount() == null
                || order.getTotalAmount()
                        .compareTo(new BigDecimal("0.50")) < 0)) {
            throw new IllegalArgumentException(
                    "Online payment must be at least CAD 0.50.");
        }
        Order savedOrder = orderRepository.save(order);
        savedOrder.setOrderNumber(
                String.format("CG-%04d", 999 + savedOrder.getId()));
        savedOrder = orderRepository.save(savedOrder);
        reserveOrderInventory(
                savedOrder,
                "PAY_AT_PICKUP".equalsIgnoreCase(paymentMethod));
        recordStatusHistory(
                savedOrder,
                null,
                savedOrder.getStatus(),
                "Customer order created");
        return savedOrder;
    }
    @Transactional
    public Order saveStripeSession(
            Long orderId,
            String stripeSessionId) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Order not found."));
        if ("Cancelled".equalsIgnoreCase(order.getStatus())
                || "Payment Cancelled".equalsIgnoreCase(order.getStatus())) {
            throw new IllegalStateException(
                    "Cancelled checkout cannot accept a session.");
        }
        if (order.getStripeSessionId() != null
                && !order.getStripeSessionId().equals(stripeSessionId)) {
            throw new IllegalStateException(
                    "A different payment session is already recorded.");
        }
        order.setStripeSessionId(stripeSessionId);
        return orderRepository.save(order);
    }
    @Transactional
    public Optional<Order> markPaymentPaid(String stripeSessionId) {
        Optional<Order> existing =
                orderRepository.findByStripeSessionId(stripeSessionId);
        if (existing.isEmpty()) {
            return Optional.empty();
        }
        Order order = orderRepository.findByIdForUpdate(
                existing.get().getId())
                .orElseThrow(() ->
                        new IllegalStateException("Order not found."));
        if ("Cancelled".equalsIgnoreCase(order.getStatus())
                || "Payment Cancelled".equalsIgnoreCase(order.getStatus())) {
            throw new IllegalStateException(
                    "Cancelled order requires payment review.");
        }
        if ("Paid".equalsIgnoreCase(order.getPaymentStatus())
                || "Refunded".equalsIgnoreCase(order.getPaymentStatus())) {
            return Optional.of(order);
        }
        try {
            Session verified =
                    paymentService.retrieveSession(stripeSessionId);
            paymentService.validateSessionForOrder(order, verified);
            if (!paymentService.isPaymentSuccessful(verified)) {
                throw new IllegalStateException(
                        "Payment is not confirmed.");
            }
        } catch (StripeException e) {
            throw new IllegalStateException(
                    "Unable to verify payment.", e);
        }
        orderInventoryService.confirmStock(order.getId());
        String previousStatus = order.getStatus();
        order.setPaymentStatus("Paid");
        order.setPaymentRecordedAt(Instant.now());
        order.setStatus("Order Placed");
        Order savedOrder = orderRepository.save(order);
        recordStatusHistory(
                savedOrder,
                previousStatus,
                savedOrder.getStatus(),
                "Online payment confirmed");
        return Optional.of(savedOrder);
    }
    @Transactional
    public Optional<Order> cancelPayment(String orderNumber) {
        Optional<Order> found =
                orderRepository.findByOrderNumber(orderNumber);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Order order = found.get();
        try {
            releaseExpiredPayment(order.getId());
        } catch (StripeException e) {
            throw new IllegalStateException(
                    "Payment verification failed.", e);
        }
        return orderRepository.findById(order.getId());
    }
    @Transactional
    public Order createGuestOrder(Order order) {
        order.setStatus("Order Placed");
        order.setRequiredTime("Not specified");
        if (!Boolean.TRUE.equals(
                businessSettingsService.getBusinessStatus()
                        .get("acceptingOrders"))) {
            throw new IllegalArgumentException(
                    "The business is currently not accepting orders.");
        }
        paymentService.calculateTotals(order);
        Order savedOrder = orderRepository.save(order);
        savedOrder.setOrderNumber(
                String.format("CG-%04d", 999 + savedOrder.getId()));
        savedOrder = orderRepository.save(savedOrder);
        reserveOrderInventory(savedOrder, true);
        recordStatusHistory(
                savedOrder,
                null,
                savedOrder.getStatus(),
                "Guest order created");
        return savedOrder;
    }
    private void validateCheckoutOrder(Order order) {
        validateCheckoutOrder(order, 12);
    }
    private void validateCheckoutOrder(Order order, int maxQuantity) {
        if (order == null) {
            throw new IllegalArgumentException(
                    "Order information is required.");
        }
        if (!VALID_ICING_COLORS.contains(order.getIcingColor())) {
            throw new IllegalArgumentException(
                    "Please select a valid icing colour.");
        }
        if (order.getCookieMessage() == null
                || order.getCookieMessage().isBlank()
                || order.getCookieMessage().length() > 40) {
            throw new IllegalArgumentException(
                    "Cookie message must be between 1 and 40 characters.");
        }
        if (order.getQuantity() < 1
                || order.getQuantity() > maxQuantity) {
            throw new IllegalArgumentException(
                    "Quantity must be between 1 and "
                    + maxQuantity + ".");
        }
        boolean pickup =
                "Pickup".equalsIgnoreCase(order.getOrderMethod());
        boolean delivery =
                "GTA Delivery".equalsIgnoreCase(order.getOrderMethod());
        if (!pickup && !delivery) {
            throw new IllegalArgumentException(
                    "Please select Pickup or GTA Delivery.");
        }
        if (order.getRequiredDate() == null) {
            throw new IllegalArgumentException(
                    "Required date is missing.");
        }
        if (order.getRequiredTime() == null
                || !order.getRequiredTime().matches("\\d{2}:\\d{2}")) {
            throw new IllegalArgumentException(
                    "Please select a valid required time.");
        }
        try {
            LocalTime.parse(order.getRequiredTime());
        } catch (Exception exception) {
            throw new IllegalArgumentException(
                    "Please select a valid required time.");
        }
        if (order.getFirstName() == null
                || order.getFirstName().isBlank()
                || order.getLastName() == null
                || order.getLastName().isBlank()) {
            throw new IllegalArgumentException(
                    "Customer name is required.");
        }
        if (order.getEmail() == null
                || !order.getEmail().matches(
                        "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException(
                    "Please enter a valid email address.");
        }
        String customerPhone = order.getPhone() == null
                ? ""
                : order.getPhone().replaceAll("\\D", "");
        if (customerPhone.length() != 10) {
            throw new IllegalArgumentException(
                    "Please enter a valid 10-digit phone number.");
        }
        if (delivery) {
            order.setDeliveryPostalCode(
                    DeliveryAddressValidator.validate(
                            order.getDeliveryStreet(),
                            order.getDeliveryUnit(),
                            order.getDeliveryCity(),
                            order.getDeliveryProvince(),
                            order.getDeliveryPostalCode()));
        }
        if (order.isGiftOrder()) {
            if (order.getRecipientName() == null
                    || order.getRecipientName().isBlank()) {
                throw new IllegalArgumentException(
                        "Gift recipient name is required.");
            }
            if (delivery) {
                String recipientPhone =
                        order.getRecipientPhone() == null
                        ? ""
                        : order.getRecipientPhone()
                                .replaceAll("\\D", "");
                if (recipientPhone.length() != 10) {
                    throw new IllegalArgumentException(
                            "Please enter a valid 10-digit recipient phone number.");
                }
            }
            if (order.getGiftMessage() != null
                    && order.getGiftMessage().length() > 250) {
                throw new IllegalArgumentException(
                        "Gift message must be 250 characters or fewer.");
            }
            if (order.getGiftInstructions() != null
                    && order.getGiftInstructions().length() > 250) {
                throw new IllegalArgumentException(
                        "Gift instructions must be 250 characters or fewer.");
            }
        }
    }
    private void reserveOrderInventory(
            Order order,
            boolean confirmImmediately) {
        Product product = productRepository
                .findByNameIgnoreCase(order.getProductName())
                .filter(p -> !p.isArchived())
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Ordered product is unavailable."));
        orderInventoryService.reserveStock(
                order.getId(),
                product.getId(),
                order.getQuantity());
        if (confirmImmediately) {
            orderInventoryService.confirmStock(order.getId());
        }
    }
    @Transactional
    public boolean releaseExpiredPayment(Long orderId)
            throws StripeException {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Order not found."));
        if ("Paid".equalsIgnoreCase(order.getPaymentStatus())
                || "Cancelled".equalsIgnoreCase(order.getStatus())
                || "Payment Cancelled".equalsIgnoreCase(order.getStatus())) {
            return false;
        }
        String sessionId = order.getStripeSessionId();
        if (sessionId == null || sessionId.isBlank()) {
            return false;
        }
        Session session = paymentService.retrieveSession(sessionId);
        paymentService.validateSessionForOrder(order, session);
        if (!"expired".equalsIgnoreCase(session.getStatus())
                || !"unpaid".equalsIgnoreCase(session.getPaymentStatus())) {
            return false;
        }
        if ("Payment Cancelled".equalsIgnoreCase(order.getStatus())) {
            return false;
        }
        String previousStatus = order.getStatus();
        orderInventoryService.releaseReservedStock(orderId);
        order.setPaymentStatus("Payment Cancelled");
        order.setStatus("Payment Cancelled");
        Order savedOrder = orderRepository.save(order);
        recordStatusHistory(
                savedOrder,
                previousStatus,
                savedOrder.getStatus(),
                "Stripe payment session expired");
        return true;
    }
    private void recordStatusHistory(
            Order order,
            String previousStatus,
            String newStatus,
            String reason) {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();
        String changedBy =
                authentication != null && authentication.isAuthenticated()
                ? authentication.getName()
                : "SYSTEM";
        OrderStatusHistory history = new OrderStatusHistory(
                order.getId(),
                order.getOrderNumber(),
                previousStatus,
                newStatus,
                reason,
                changedBy);
        statusHistoryRepository.save(history);
    }
    @Transactional(readOnly = true)
    public List<OrderStatusHistory> getOrderStatusHistory(Long id) {
        if (!orderRepository.existsById(id)) {
            throw new IllegalArgumentException("Order not found.");
        }
        return statusHistoryRepository
                .findByOrderIdOrderByChangedAtDesc(id);
    }
    public boolean hasEditableOrderStatus(Order order) {
        if (order == null || order.getStatus() == null) {
            return false;
        }
        String status = order.getStatus();
        return "Pending".equalsIgnoreCase(status)
                || "Order Placed".equalsIgnoreCase(status)
                || "Awaiting Payment".equalsIgnoreCase(status);
    }
    private void validateEditableOrderStatus(Order order) {
        if (!hasEditableOrderStatus(order)) {
            throw new IllegalArgumentException(
                    "This order is no longer eligible "
                    + "for changes or cancellation.");
        }
    }
    public ZonedDateTime getOrderChangeDeadline(Order order) {
        if (order == null
                || order.getRequiredDate() == null
                || order.getRequiredTime() == null) {
            throw new IllegalArgumentException(
                    "Order schedule is unavailable.");
        }
        LocalTime requiredTime;
        try {
            requiredTime = LocalTime.parse(order.getRequiredTime());
        } catch (java.time.format.DateTimeParseException ex) {
            throw new IllegalArgumentException(
                    "Order time is invalid or unavailable.");
        }
        ZonedDateTime requiredDateTime = ZonedDateTime.of(
                order.getRequiredDate(),
                requiredTime,
                BUSINESS_ZONE);
        return requiredDateTime.minusHours(ORDER_CHANGE_NOTICE_HOURS);
    }
    public boolean isOrderChangeEligible(Order order) {
        if (!hasEditableOrderStatus(order)) {
            return false;
        }
        try {
            ZonedDateTime deadline = getOrderChangeDeadline(order);
            return !ZonedDateTime.now(BUSINESS_ZONE).isAfter(deadline);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
    private void validateOrderChangeEligibility(Order order) {
        validateEditableOrderStatus(order);
        ZonedDateTime deadline = getOrderChangeDeadline(order);
        if (ZonedDateTime.now(BUSINESS_ZONE).isAfter(deadline)) {
            throw new IllegalArgumentException(
                    "Order changes and cancellations "
                    + "require at least 24 hours' notice.");
        }
    }
    private void validateCancellationDetails(
            String reason,
            String comments) {
        if (reason == null
                || !VALID_CANCELLATION_REASONS.contains(reason.trim())) {
            throw new IllegalArgumentException(
                    "Please select a valid cancellation reason.");
        }
        if (comments != null && comments.length() > 1000) {
            throw new IllegalArgumentException(
                    "Cancellation comments cannot exceed 1000 characters.");
        }
    }
    private void applyCancellationDetails(
            Order order,
            String reason,
            String comments,
            BigDecimal refundAmount) {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();
        String cancelledBy =
                authentication != null && authentication.isAuthenticated()
                ? authentication.getName()
                : "SYSTEM";
        String previousStatus = order.getStatus();
        order.setCancellationReason(reason.trim());
        order.setCancellationComments(
                comments == null ? null : comments.trim());
        order.setCancelledAt(Instant.now());
        order.setCancelledBy(cancelledBy);
        order.setRefundAmount(refundAmount);
        order.setRefundStatus(
                refundAmount.signum() > 0 ? "Pending" : "Not Required");
        order.setStatus("Cancelled");
        recordStatusHistory(
                order,
                previousStatus,
                "Cancelled",
                reason.trim());
    }
    private Order cancelUnpaidPickupOrder(
            Long id,
            String reason,
            String comments) {
        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Order not found."));
        validateOrderChangeEligibility(order);
        validateCancellationDetails(reason, comments);
        if (!"Pay at Pickup".equalsIgnoreCase(order.getPaymentMethod())
                || !"Pickup".equalsIgnoreCase(order.getOrderMethod())
                || !"Payment Pending"
                        .equalsIgnoreCase(order.getPaymentStatus())
                || (order.getStripeSessionId() != null
                && !order.getStripeSessionId().isBlank())) {
            throw new IllegalArgumentException(
                    "This order requires separate payment verification.");
        }
        orderInventoryService.restoreCancelledOrderStock(id);
        applyCancellationDetails(
                order,
                reason,
                comments,
                BigDecimal.ZERO);
        order.setPaymentStatus("Payment Cancelled");
        return orderRepository.save(order);
    }
    private void validateCustomerOrderOwnership(Long id) {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof
                        org.springframework.security.authentication
                                .AnonymousAuthenticationToken) {
            throw new SecurityException(
                    "Customer authentication is required.");
        }
        String email = authentication.getName();
        if (orderRepository
                .findByIdAndCustomer_EmailIgnoreCase(id, email)
                .isEmpty()) {
            throw new SecurityException(
                    "You are not authorized to manage this order.");
        }
    }
    @Transactional
    public Order cancelCustomerPickupOrder(
            Long id,
            String reason,
            String comments) {
        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new SecurityException("Order is unavailable."));
        validateCustomerOrderOwnership(id);
        return cancelAuthorizedOrder(order, reason, comments);
    }
    @Transactional
    public Order cancelGuestOrder(
            Long id,
            String reason,
            String comments) {
        Order order = orderRepository.findByIdForUpdate(id)
                .filter(o -> o.getCustomer() == null)
                .orElseThrow(() ->
                        new SecurityException("Order unavailable."));
        return cancelAuthorizedOrder(order, reason, comments);
    }
    private Order cancelAuthorizedOrder(
            Order order,
            String reason,
            String comments) {
        Long id = order.getId();
        validateOrderChangeEligibility(order);
        validateCancellationDetails(reason, comments);
        if ("Pay at Pickup".equalsIgnoreCase(order.getPaymentMethod())) {
            return cancelUnpaidPickupOrder(id, reason, comments);
        }
        if (!"Online Card".equalsIgnoreCase(order.getPaymentMethod())) {
            throw new IllegalArgumentException(
                    "Unsupported payment method.");
        }
        String sessionId = order.getStripeSessionId();
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalStateException(
                    "Payment session requires verification.");
        }
        try {
            Session session = paymentService.retrieveSession(sessionId);
            if (session.getMetadata() == null
                    || !String.valueOf(id)
                            .equals(session.getMetadata().get("orderId"))) {
                throw new IllegalStateException(
                        "Payment does not match this order.");
            }
            paymentService.validateSessionForOrder(order, session);
            if ("open".equalsIgnoreCase(session.getStatus())) {
                session = paymentService.expireCheckoutSession(sessionId);
            }
            BigDecimal refundAmount = BigDecimal.ZERO;
            boolean paid =
                    paymentService.isPaymentSuccessful(session);
            if (paid) {
                refundAmount =
                        paymentService.getVerifiedPaidAmount(session);
                if (refundAmount.signum() <= 0) {
                    throw new IllegalStateException(
                            "Invalid original payment amount.");
                }
            } else if (!"expired".equalsIgnoreCase(session.getStatus())
                    || !"unpaid".equalsIgnoreCase(session.getPaymentStatus())
                    || "Paid".equalsIgnoreCase(order.getPaymentStatus())) {
                throw new IllegalStateException(
                        "Payment requires reconciliation.");
            }
            orderInventoryService.restoreCancelledOrderStock(id);
            applyCancellationDetails(
                    order,
                    reason,
                    comments,
                    refundAmount);
            order.setPaymentStatus(
                    paid ? "Paid" : "Payment Cancelled");
            return orderRepository.save(order);
        } catch (StripeException ex) {
            throw new IllegalStateException(
                    "Unable to verify online payment.", ex);
        }
    }
    @Transactional
    public Order processCustomerCancellationRefund(Long id) {
        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new SecurityException("Order is unavailable."));
        validateCustomerOrderOwnership(id);
        return processCancellationRefund(order);
    }
    @Transactional
    public Order processGuestCancellationRefund(Long id) {
        return processCancellationRefund(
                orderRepository.findByIdForUpdate(id)
                        .filter(o -> o.getCustomer() == null)
                        .orElseThrow(() ->
                                new SecurityException(
                                        "Order unavailable.")));
    }
    @Transactional
    public Order processOwnerCancellationRefund(Long id) {
        return processCancellationRefund(
                orderRepository.findByIdForUpdate(id)
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Order not found.")));
    }
    private Order processCancellationRefund(Order order) {
        if (!"Cancelled".equalsIgnoreCase(order.getStatus())) {
            throw new IllegalArgumentException(
                    "The order has not been cancelled.");
        }
        if (order.getRefundAmount() == null
                || order.getRefundAmount().signum() <= 0) {
            return order;
        }
        try {
            Refund refund;
            if (order.getStripeRefundId() != null
                    && !order.getStripeRefundId().isBlank()) {
                refund = paymentService.retrieveRefund(
                        order.getStripeRefundId());
            } else {
                if (!"Pending".equalsIgnoreCase(order.getRefundStatus())) {
                    return order;
                }
                if (order.getCancelledAt() == null
                        || Instant.now().isAfter(
                                order.getCancelledAt()
                                        .plusSeconds(23 * 60 * 60))) {
                    order.setRefundStatus("Review Required");
                    return orderRepository.save(order);
                }
                refund = paymentService.createCancellationRefund(order);
                order.setStripeRefundId(refund.getId());
            }
            applyRefundResult(order, refund);
        } catch (StripeException
                | IllegalStateException
                | IllegalArgumentException ex) {
            order.setRefundStatus("Review Required");
        }
        return orderRepository.save(order);
    }
    private void applyRefundResult(Order order, Refund refund) {
        String refundStatus =
                paymentService.mapRefundStatus(refund);
        order.setRefundStatus(refundStatus);
        if ("Refunded".equalsIgnoreCase(refundStatus)) {
            order.setPaymentStatus("Refunded");
        }
    }
    @Transactional(readOnly = true)
    public List<Order> getPaymentOrders(
            String paymentStatus,
            String paymentMethod) {
        List<Order> orders;
        if (paymentStatus != null && !paymentStatus.isBlank()) {
            orders = orderRepository.findByPaymentStatusIgnoreCase(
                    paymentStatus.trim());
        } else if (paymentMethod != null && !paymentMethod.isBlank()) {
            orders = orderRepository.findByPaymentMethodIgnoreCase(
                    paymentMethod.trim());
        } else {
            orders = orderRepository.findAll();
        }
        return orders.stream()
                .filter(order ->
                        paymentMethod == null
                        || paymentMethod.isBlank()
                        || paymentMethod.trim()
                                .equalsIgnoreCase(order.getPaymentMethod()))
                .sorted((a, b) -> b.getId().compareTo(a.getId()))
                .toList();
    }
    @Transactional(readOnly = true)
    public Map<String, Object> getPaymentSummary() {
        List<Order> orders = orderRepository.findAll();
        long paidOrders = orders.stream()
                .filter(o -> "Paid".equalsIgnoreCase(o.getPaymentStatus()))
                .count();
        long pendingOrders = orders.stream()
                .filter(o -> "Payment Pending"
                        .equalsIgnoreCase(o.getPaymentStatus()))
                .count();
        long cancelledPayments = orders.stream()
                .filter(o -> "Payment Cancelled"
                        .equalsIgnoreCase(o.getPaymentStatus()))
                .count();
        long refundedOrders = orders.stream()
                .filter(o -> "Refunded"
                        .equalsIgnoreCase(o.getPaymentStatus()))
                .count();
        BigDecimal paidTotal = orders.stream()
                .filter(o -> "Paid".equalsIgnoreCase(o.getPaymentStatus()))
                .map(Order::getTotalAmount)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal refundedTotal = orders.stream()
                .filter(o ->
                        "Refunded".equalsIgnoreCase(o.getRefundStatus())
                        || "Partially Refunded"
                                .equalsIgnoreCase(o.getRefundStatus()))
                .map(Order::getRefundAmount)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long refundsRequiringAttention = orders.stream()
                .filter(o ->
                        "Failed".equalsIgnoreCase(o.getRefundStatus())
                        || "Review Required"
                                .equalsIgnoreCase(o.getRefundStatus())
                        || "Pending".equalsIgnoreCase(o.getRefundStatus())
                        || "Processing".equalsIgnoreCase(o.getRefundStatus()))
                .count();
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalOrders", orders.size());
        summary.put("paidOrders", paidOrders);
        summary.put("pendingPayments", pendingOrders);
        summary.put("cancelledPayments", cancelledPayments);
        summary.put("refundedOrders", refundedOrders);
        summary.put("paidOrderTotal", paidTotal);
        summary.put("refundedTotal", refundedTotal);
        summary.put("refundsRequiringAttention", refundsRequiringAttention);
        return summary;
    }
    @Transactional
    public Order recordPickupPayment(Long id, BigDecimal amount) {
        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Order not found."));
        if (!"Pay at Pickup".equalsIgnoreCase(order.getPaymentMethod())
                || !"Pickup".equalsIgnoreCase(order.getOrderMethod())
                || (order.getStripeSessionId() != null
                && !order.getStripeSessionId().isBlank())) {
            throw new IllegalArgumentException(
                    "This is not a Pay at Pickup order.");
        }
        if ("Cancelled".equalsIgnoreCase(order.getStatus())
                || "Payment Cancelled".equalsIgnoreCase(order.getStatus())) {
            throw new IllegalArgumentException(
                    "Cancelled orders cannot accept payment.");
        }
        if ("Paid".equalsIgnoreCase(order.getPaymentStatus())) {
            return order;
        }
        if (!"Payment Pending".equalsIgnoreCase(order.getPaymentStatus())) {
            throw new IllegalArgumentException(
                    "Order payment status does not permit payment.");
        }
        if (amount == null
                || order.getTotalAmount() == null
                || amount.signum() < 0
                || amount.compareTo(order.getTotalAmount()) != 0) {
            throw new IllegalArgumentException(
                    "Collected amount must match the order total.");
        }
        order.setPaymentStatus("Paid");
        order.setPaymentRecordedAt(Instant.now());
        recordStatusHistory(
                order,
                order.getStatus(),
                order.getStatus(),
                "Pickup payment recorded: CAD " + amount);
        return orderRepository.save(order);
    }
    @Transactional
    public Order refreshRefundStatus(Long id) {
        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Order not found."));
        if (order.getStripeRefundId() == null
                || order.getStripeRefundId().isBlank()) {
            throw new IllegalArgumentException(
                    "No Stripe refund is associated with this order.");
        }
        try {
            Refund refund = paymentService.retrieveRefund(
                    order.getStripeRefundId());
            applyRefundResult(order, refund);
            return orderRepository.save(order);
        } catch (StripeException ex) {
            throw new IllegalStateException(
                    "Unable to retrieve refund status.", ex);
        }
    }
    public record OrderChangeRequest(
            String icingColor,
            String cookieMessage,
            LocalDate requiredDate,
            String requiredTime,
            String firstName,
            String lastName,
            String phone,
            String email,
            Integer quantity,
            Boolean giftOrder,
            String recipientName,
            String recipientPhone,
            String giftMessage,
            String giftInstructions) {
    }
    @Transactional
    public Order changeCustomerOrder(
            Long id,
            OrderChangeRequest input) {
        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new SecurityException("Order unavailable."));
        validateCustomerOrderOwnership(id);
        return applyOrderChangeRequest(order, input);
    }
    @Transactional
    public Order changeGuestOrder(
            Long id,
            OrderChangeRequest input) {
        Order order = orderRepository.findByIdForUpdate(id)
                .filter(o -> o.getCustomer() == null)
                .orElseThrow(() ->
                        new SecurityException("Order unavailable."));
        return applyOrderChangeRequest(order, input);
    }
    private int prepareOrderChange(
            Order order,
            OrderChangeRequest input) {
        validateOrderChangeEligibility(order);
        if (input == null) {
            throw new IllegalArgumentException(
                    "Order change details are required.");
        }
        int previousQuantity = order.getQuantity();
        int quantity = input.quantity() == null
                ? previousQuantity
                : input.quantity();
        if (quantity != previousQuantity
                && (previousQuantity > 12
                || quantity < 1
                || quantity > 12
                || !"Pay at Pickup"
                        .equalsIgnoreCase(order.getPaymentMethod())
                || !"Pickup".equalsIgnoreCase(order.getOrderMethod())
                || !"Payment Pending"
                        .equalsIgnoreCase(order.getPaymentStatus())
                || (order.getStripeSessionId() != null
                && !order.getStripeSessionId().isBlank()))) {
            throw new IllegalArgumentException(
                    "Quantity changes are supported only for "
                    + "unpaid regular pickup orders.");
        }
        if (input.icingColor() != null) {
            order.setIcingColor(input.icingColor());
        }
        if (input.cookieMessage() != null) {
            order.setCookieMessage(input.cookieMessage());
        }
        if (input.requiredDate() != null) {
            order.setRequiredDate(input.requiredDate());
        }
        if (input.requiredTime() != null) {
            order.setRequiredTime(input.requiredTime());
        }
        if (input.firstName() != null) {
            order.setFirstName(input.firstName());
        }
        if (input.lastName() != null) {
            order.setLastName(input.lastName());
        }
        if (input.phone() != null) {
            order.setPhone(input.phone());
        }
        if (input.email() != null) {
            order.setEmail(input.email());
        }
        if (input.giftOrder() != null) {
            order.setGiftOrder(input.giftOrder());
        }
        if (order.isGiftOrder()) {
            if (input.recipientName() != null) {
                order.setRecipientName(input.recipientName());
            }
            if (input.recipientPhone() != null) {
                order.setRecipientPhone(input.recipientPhone());
            }
            if (input.giftMessage() != null) {
                order.setGiftMessage(input.giftMessage());
            }
            if (input.giftInstructions() != null) {
                order.setGiftInstructions(input.giftInstructions());
            }
        } else {
            order.setRecipientName(null);
            order.setRecipientPhone(null);
            order.setGiftMessage(null);
            order.setGiftInstructions(null);
        }
        order.setQuantity(quantity);
        validateCheckoutOrder(
                order,
                Math.max(12, previousQuantity));
        if (!isOrderChangeEligible(order)) {
            throw new IllegalArgumentException(
                    "The new schedule must allow at least 24 hours notice.");
        }
        businessSettingsService.validateNewOrder(
                order.getRequiredDate(),
                LocalTime.parse(order.getRequiredTime()),
                order.getOrderMethod());
        if (quantity != previousQuantity) {
            paymentService.repriceUnpaidPickup(order);
        }
        return previousQuantity;
    }
    private Order savePreparedChange(
            Order order,
            int previousQuantity) {
        if (order.getQuantity() != previousQuantity) {
            orderInventoryService.resizeConfirmedPickupStock(
                    order.getId(),
                    order.getProductName(),
                    previousQuantity,
                    order.getQuantity());
        }
        recordStatusHistory(
                order,
                order.getStatus(),
                order.getStatus(),
                "Customer order information updated");
        return orderRepository.save(order);
    }
    private Order applyOrderChangeRequest(
            Order order,
            OrderChangeRequest input) {
        int previousQuantity = prepareOrderChange(order, input);
        return savePreparedChange(order, previousQuantity);
    }
    @Transactional
    public Order createApprovedBulkPickupOrder(
            Order order,
            String token) {
        if (order == null
                || order.getQuantity() <= 12
                || !"Pickup".equalsIgnoreCase(order.getOrderMethod())) {
            throw new IllegalArgumentException(
                    "Only approved bulk pickup "
                    + "orders are supported.");
        }
        validateCheckoutOrder(order, 1000);
        businessSettingsService.validateNewOrder(
                order.getRequiredDate(),
                LocalTime.parse(order.getRequiredTime()),
                order.getOrderMethod());
        if (ZonedDateTime.of(
                order.getRequiredDate(),
                LocalTime.parse(order.getRequiredTime()),
                BUSINESS_ZONE)
                .isBefore(ZonedDateTime.now(BUSINESS_ZONE).plusHours(24))) {
            throw new IllegalArgumentException(
                    "Bulk pickup requires at least 24 hours notice.");
        }
        if (orderRepository.findByCheckoutToken(token).isPresent()) {
            throw new IllegalArgumentException(
                    "Bulk request already confirmed.");
        }
        order.setCheckoutToken(token);
        order.setPaymentMethod("Pay at Pickup");
        order.setPaymentStatus("Payment Pending");
        order.setStatus("Order Placed");
        paymentService.calculateBulkTotals(order);
        Order saved = orderRepository.save(order);
        saved.setOrderNumber(
                String.format("CG-%04d", 999 + saved.getId()));
        saved = orderRepository.save(saved);
        reserveOrderInventory(saved, true);
        recordStatusHistory(
                saved,
                null,
                saved.getStatus(),
                "Bulk pickup order confirmed");
        return saved;
    }
    @Transactional
    public Order refreshOnlinePayment(Long id) {
        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Order not found."));
        if (!"Online Card".equalsIgnoreCase(order.getPaymentMethod())
                || order.getStripeSessionId() == null
                || order.getStripeSessionId().isBlank()) {
            throw new IllegalArgumentException(
                    "No online checkout session exists.");
        }
        if ("Cancelled".equalsIgnoreCase(order.getStatus())
                || "Payment Cancelled".equalsIgnoreCase(order.getStatus())
                || "Refunded".equalsIgnoreCase(order.getPaymentStatus())) {
            return order;
        }
        try {
            Session session = paymentService.retrieveSession(
                    order.getStripeSessionId());
            paymentService.validateSessionForOrder(order, session);
            if (paymentService.isPaymentSuccessful(session)) {
                return markPaymentPaid(session.getId())
                        .orElseThrow(() ->
                                new IllegalStateException(
                                        "Order unavailable."));
            }
            if ("expired".equalsIgnoreCase(session.getStatus())
                    && "unpaid".equalsIgnoreCase(session.getPaymentStatus())) {
                releaseExpiredPayment(id);
            }
            return orderRepository.findById(id)
                    .orElseThrow(() ->
                            new IllegalStateException(
                                    "Order unavailable."));
        } catch (StripeException e) {
            throw new IllegalStateException(
                    "Payment verification unavailable.", e);
        }
    }
    public Order previewOrderChange(
            Order order,
            OrderChangeRequest input) {
        Order preview = new Order();
        org.springframework.beans.BeanUtils.copyProperties(
                order,
                preview);
        prepareOrderChange(preview, input);
        return preview;
    }
    public List<Object> orderSnapshot(Order order) {
        return java.util.Arrays.asList(
                order.getId(),
                order.getStatus(),
                order.getPaymentStatus(),
                order.getPaymentMethod(),
                order.getStripeSessionId(),
                order.getProductName(),
                order.getUnitPrice(),
                order.getTotalAmount(),
                order.getQuantity(),
                order.getOrderMethod(),
                order.getRequiredDate(),
                order.getRequiredTime(),
                order.getIcingColor(),
                order.getCookieMessage(),
                order.getFirstName(),
                order.getLastName(),
                order.getEmail(),
                order.getPhone(),
                order.getDeliveryStreet(),
                order.getDeliveryUnit(),
                order.getDeliveryCity(),
                order.getDeliveryProvince(),
                order.getDeliveryPostalCode(),
                order.isGiftOrder(),
                order.getRecipientName(),
                order.getRecipientPhone(),
                order.getGiftMessage(),
                order.getGiftInstructions());
    }
    @Transactional
    public Order confirmReviewedChange(
            Long id,
            OrderChangeRequest input,
            List<Object> snapshot,
            BigDecimal expectedTotal,
            boolean guest) {
        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new SecurityException("Order unavailable."));
        if (guest) {
            if (order.getCustomer() != null) {
                throw new SecurityException(
                        "Order unavailable.");
            }
        } else {
            validateCustomerOrderOwnership(id);
        }
        if (!orderSnapshot(order).equals(snapshot)) {
            throw new IllegalStateException(
                    "The order has changed. Please review it again.");
        }
        int previousQuantity = prepareOrderChange(order, input);
        if (expectedTotal == null
                || order.getTotalAmount() == null
                || expectedTotal.compareTo(order.getTotalAmount()) != 0) {
            throw new IllegalStateException(
                    "Order pricing changed. Please review again.");
        }
        return savePreparedChange(order, previousQuantity);
    }
    public BigDecimal previewCancellation(
            Order order,
            String reason,
            String comments) {
        validateOrderChangeEligibility(order);
        validateCancellationDetails(reason, comments);
        if ("Pay at Pickup".equalsIgnoreCase(order.getPaymentMethod())) {
            if ("Pickup".equalsIgnoreCase(order.getOrderMethod())
                    && "Payment Pending"
                            .equalsIgnoreCase(order.getPaymentStatus())
                    && (order.getStripeSessionId() == null
                    || order.getStripeSessionId().isBlank())) {
                return BigDecimal.ZERO;
            }
            throw new IllegalArgumentException(
                    "This order requires staff payment review.");
        }
        if (!"Online Card".equalsIgnoreCase(order.getPaymentMethod())
                || order.getStripeSessionId() == null
                || order.getStripeSessionId().isBlank()) {
            throw new IllegalArgumentException(
                    "Payment information cannot be verified.");
        }
        try {
            Session session = paymentService.retrieveSession(
                    order.getStripeSessionId());
            paymentService.validateSessionForOrder(order, session);
            if (paymentService.isPaymentSuccessful(session)) {
                return paymentService.getVerifiedPaidAmount(session);
            }
            if ("unpaid".equalsIgnoreCase(session.getPaymentStatus())
                    && ("open".equalsIgnoreCase(session.getStatus())
                    || "expired".equalsIgnoreCase(session.getStatus()))
                    && !"Paid".equalsIgnoreCase(order.getPaymentStatus())) {
                return BigDecimal.ZERO;
            }
            throw new IllegalStateException(
                    "Payment requires reconciliation.");
        } catch (StripeException ex) {
            throw new IllegalStateException(
                    "Unable to verify online payment.", ex);
        }
    }
    @Transactional
    public Order confirmReviewedCancellation(
            Long id,
            String reason,
            String comments,
            List<Object> snapshot,
            BigDecimal expectedRefund,
            boolean guest) {
        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new SecurityException("Order unavailable."));
        if (guest) {
            if (order.getCustomer() != null) {
                throw new SecurityException(
                        "Order unavailable.");
            }
        } else {
            validateCustomerOrderOwnership(id);
        }
        if (!orderSnapshot(order).equals(snapshot)) {
            throw new IllegalStateException(
                    "The order has changed. Please review again.");
        }
        BigDecimal refund = previewCancellation(
                order,
                reason,
                comments);
        if (expectedRefund == null
                || refund.compareTo(expectedRefund) != 0) {
            throw new IllegalStateException(
                    "Refund information changed. Please review again.");
        }
        return cancelAuthorizedOrder(
                order,
                reason,
                comments);
    }
    public record OwnerRefundRequest(
            BigDecimal amount,
            String reason,
            String requestId,
            Instant requestedAt,
            Boolean confirmed) {
    }
    @Transactional
    public Map<String, Object> processAdditionalRefund(
            Long id,
            OwnerRefundRequest input) {
        if (!Boolean.TRUE.equals(input.confirmed())) {
            throw new IllegalArgumentException(
                    "Refund confirmation is required.");
        }
        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Order not found."));
        if (!"Online Card".equalsIgnoreCase(order.getPaymentMethod())) {
            throw new IllegalArgumentException(
                    "Direct refunds require an online Stripe payment.");
        }
        try {
            paymentService.createAdditionalRefund(
                    order,
                    input.amount(),
                    input.reason(),
                    input.requestId(),
                    input.requestedAt());
            Map<String, Object> details =
                    paymentService.getVerifiedPaymentDetails(order);
            synchronizeAdditionalRefund(order, details);
            return details;
        } catch (StripeException ex) {
            throw new IllegalStateException(
                    "Refund requires provider verification. "
                    + "Refresh history before retrying.");
        }
    }
    @Transactional
    public Map<String, Object> refreshAdditionalRefund(Long id) {
        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Order not found."));
        if (!"Completed".equalsIgnoreCase(order.getStatus())
                || !"Online Card".equalsIgnoreCase(order.getPaymentMethod())) {
            throw new IllegalArgumentException(
                    "Use the existing cancellation refund workflow.");
        }
        try {
            Map<String, Object> details =
                    paymentService.getVerifiedPaymentDetails(order);
            synchronizeAdditionalRefund(order, details);
            return details;
        } catch (StripeException ex) {
            throw new IllegalStateException(
                    "Stripe refund information is unavailable.", ex);
        }
    }
    private void synchronizeAdditionalRefund(
            Order order,
            Map<String, Object> details) {
        BigDecimal refunded =
                (BigDecimal) details.get("successfulRefundAmount");
        BigDecimal paid =
                (BigDecimal) details.get("actualAmountPaid");
        BigDecimal remaining =
                (BigDecimal) details.get("remainingRefundableBalance");
        order.setRefundAmount(refunded);
        if (refunded.compareTo(paid) == 0) {
            order.setRefundStatus("Refunded");
            order.setPaymentStatus("Refunded");
        } else if (remaining.compareTo(paid.subtract(refunded)) < 0) {
            order.setRefundStatus("Processing");
        } else if (refunded.signum() > 0) {
            order.setRefundStatus("Partially Refunded");
        } else {
            order.setRefundStatus("Not Required");
        }
        orderRepository.save(order);
    }
}
