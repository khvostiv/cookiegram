package com.cookiegram.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cookiegram.model.Order;
import com.cookiegram.model.OrderStatusHistory;
import com.cookiegram.model.Staff;
import com.cookiegram.repository.OrderRepository;
import com.cookiegram.repository.OrderStatusHistoryRepository;
import com.cookiegram.repository.StaffRepository;

import lombok.RequiredArgsConstructor;

/**
 * Manages staff order assignments, assisted pickup orders,
 * assigned deliveries and delivery status updates.
 *
 */
@Service
@RequiredArgsConstructor
public class StaffOrderService {

    private final OrderRepository orders;

    private final StaffRepository staff;

    private final OrderStatusHistoryRepository history;

    private final OrderService orderService;

    private static final Set<String> TERMINAL =
            Set.of("Completed", "Cancelled", "Payment Cancelled");

    private static final Set<String> ISSUE_REASONS = Set.of(
            "Recipient unavailable",
            "Unable to contact recipient",
            "Incorrect delivery address",
            "Unable to access delivery location",
            "Recipient refused delivery",
            "Delivery safety concern",
            "Other");

    /**
     * Request for updating an assigned delivery.
     */
    public record DeliveryUpdate(
            String status,
            String reason,
            String notes) {
    }

    /**
     * Request for creating a staff-assisted guest pickup order.
     */
    public record AssistedPickup(
            String checkoutToken,
            Long productId,
            String occasion,
            String icingColor,
            String cookieMessage,
            int quantity,
            LocalDate requiredDate,
            String requiredTime,
            String firstName,
            String lastName,
            String email,
            String phone,
            boolean giftOrder,
            String recipientName,
            String recipientPhone,
            String giftMessage,
            String giftInstructions) {
    }

    /**
     * Checks the active staff role and individual permission.
     */
    private Staff requireStaff(
            String email, String role, String permission) {

        Staff member = staff.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new SecurityException("Account unavailable."));

        validateStaff(member, role, permission);

        return member;
    }

    /**
     * Validates active staff access.
     */
    private void validateStaff(
            Staff member, String role, String permission) {

        if (!member.isActive()
                || !role.equalsIgnoreCase(member.getRole())
                || (permission != null
                    && !member.hasPermission(permission))) {

            throw new SecurityException("Access denied.");
        }
    }

    /**
     * Locks the staff member and rechecks current permissions.
     */
    private Staff lockStaff(
            String email, String role, String permission) {

        Staff current = requireStaff(email, role, permission);

        Staff locked = staff.findByIdForUpdate(current.getId())
                .orElseThrow(() ->
                        new SecurityException("Account unavailable."));

        validateStaff(locked, role, permission);

        return locked;
    }

    /**
     * Determines whether an order is closed.
     */
    private boolean terminal(Order order) {

        return TERMINAL.stream()
                .anyMatch(status ->
                        status.equalsIgnoreCase(order.getStatus()))
                || "Payment Cancelled".equalsIgnoreCase(
                        order.getPaymentStatus());
    }

    /**
     * Provides the permission associated with an assignment role.
     */
    private String permissionFor(String role) {

        return switch (role) {

            case "BAKER" -> "MANAGE_PREPARATION";

            case "ORDER_TAKING" -> "MANAGE_ORDERS";

            case "DELIVERY" -> "MANAGE_DELIVERY";

            default -> throw new IllegalArgumentException(
                    "Unsupported assignment role.");
        };
    }

    /**
     * Retrieves an order and acquires a database lock.
     */
    private Order lockedOrder(Long id) {

        return orders.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Order not found."));
    }

    /**
     * Records order workflow and assignment history.
     */
    private void recordHistory(
            Order order,
            String previous,
            String updated,
            String reason,
            String email) {

        history.save(new OrderStatusHistory(
                order.getId(),
                order.getOrderNumber(),
                previous,
                updated,
                reason,
                email));
    }

    /**
     * Returns the persisted staff assignments.
     */
    private Map<String, Object> assignmentView(Order order) {

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("orderId", order.getId());

        result.put("bakerStaffId", order.getBakerStaffId());

        result.put("orderTakingStaffId",
                order.getOrderTakingStaffId());

        result.put("deliveryStaffId",
                order.getDeliveryStaffId());

        return result;
    }

    /**
     * Retrieves order assignments for the owner.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getAssignments(
            Long id, String email) {

        requireStaff(email, "OWNER", null);

        return assignmentView(
                orders.findById(id).orElseThrow(() ->
                        new IllegalArgumentException(
                                "Order not found.")));
    }

    /**
     * Assigns, reassigns or unassigns an active order.
     *
     * Validates the selected staff role and permission.
     */
    @Transactional
    public Map<String, Object> assign(
            Long id,
            String requestedRole,
            Long staffId,
            String email) {

        requireStaff(email, "OWNER", null);

        if (requestedRole == null) {

            throw new IllegalArgumentException(
                    "Assignment role is required.");
        }

        String role = requestedRole.trim()
                .toUpperCase(Locale.ROOT);

        String permission = permissionFor(role);

        if (staffId != null) {

            Staff member = staff.findByIdForUpdate(staffId)
                    .orElseThrow(() ->
                            new IllegalArgumentException(
                                    "Staff member not found."));

            validateStaff(member, role, permission);
        }

        Order order = lockedOrder(id);

        if (terminal(order)
                || "Out for Delivery"
                        .equalsIgnoreCase(order.getStatus())) {

            throw new IllegalArgumentException(
                    "This order cannot be reassigned.");
        }

        if ("DELIVERY".equals(role)) {

            if (!"GTA Delivery"
                    .equalsIgnoreCase(order.getOrderMethod())
                    || !"Paid".equalsIgnoreCase(
                            order.getPaymentStatus())) {

                throw new IllegalArgumentException(
                        "Only confirmed delivery orders "
                        + "can be assigned to delivery staff.");
            }
        }

        Long previousId = switch (role) {

            case "BAKER" -> order.getBakerStaffId();

            case "ORDER_TAKING" ->
                    order.getOrderTakingStaffId();

            case "DELIVERY" -> order.getDeliveryStaffId();

            default -> null;
        };

        if (Objects.equals(previousId, staffId)) {

            return assignmentView(order);
        }

        switch (role) {

            case "BAKER" ->
                order.setBakerStaffId(staffId);

            case "ORDER_TAKING" ->
                order.setOrderTakingStaffId(staffId);

            case "DELIVERY" ->
                order.setDeliveryStaffId(staffId);

            default -> throw new IllegalArgumentException(
                    "Unsupported assignment role.");
        }

        orders.save(order);

        recordHistory(
                order,
                order.getStatus(),
                order.getStatus(),
                role + " assignment changed from "
                    + previousId + " to " + staffId,
                email);

        return assignmentView(order);
    }

    /**
     * Determines the delivery workflow status.
     */
    private String deliveryStatus(Order order) {

        String status = order.getStatus();

        if ("Completed".equalsIgnoreCase(status))
            return "Delivered";

        if ("Delivery Unsuccessful".equalsIgnoreCase(status))
            return "Unsuccessful";

        if ("Out for Delivery".equalsIgnoreCase(status))
            return "Out for Delivery";

        if ("Ready".equalsIgnoreCase(status))
            return "Ready";

        if ("Preparing".equalsIgnoreCase(status))
            return "Preparing";

        if (terminal(order))
            return "Cancelled";

        return "Upcoming";
    }

    /**
     * Returns the preparation status for a delivery order.
     */
    private String preparationStatus(Order order) {

        String status = deliveryStatus(order);

        if (Set.of("Delivered", "Out for Delivery", "Unsuccessful")
                .contains(status)) {

            return "Ready";
        }

        return order.getStatus();
    }

    /**
     * Determines the order type.
     */
    private String orderType(Order order) {

        if (order.getQuantity() > 12) {
            return "Bulk";
        }

        return order.isGiftOrder() ? "Gift" : "Standard";
    }

    /**
     * Returns delivery details without exposing
     * internal Stripe identifiers or checkout tokens.
     */
    private Map<String, Object> deliveryView(Order order) {

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("id", order.getId());

        result.put("orderNumber", order.getOrderNumber());

        result.put("productName", order.getProductName());

        result.put("quantity", order.getQuantity());

        result.put("orderType", orderType(order));

        result.put("status", order.getStatus());

        result.put("deliveryStatus", deliveryStatus(order));

        result.put("preparationStatus", preparationStatus(order));

        result.put("deliveryDate", order.getRequiredDate());

        result.put("deliveryTime", order.getRequiredTime());

        String recipient = order.isGiftOrder()
                ? order.getRecipientName()
                : order.getFirstName() + " " + order.getLastName();

        result.put("recipientName", recipient);

        result.put("recipientPhone", order.isGiftOrder()
                ? order.getRecipientPhone()
                : order.getPhone());

        result.put("deliveryAddress", order.getDeliveryStreet());

        result.put("unitNumber", order.getDeliveryUnit());

        result.put("deliveryCity", order.getDeliveryCity());

        result.put("deliveryProvince", order.getDeliveryProvince());

        result.put("postalCode", order.getDeliveryPostalCode());

        result.put("giftOrder", order.isGiftOrder());

        result.put("giftRecipient", order.getRecipientName());

        result.put("deliveryInstructions", order.getDeliveryInstructions() != null
                ? order.getDeliveryInstructions() : order.getGiftInstructions());
        result.put("paymentStatus", order.getPaymentStatus());
        result.put("paymentMethod", order.getPaymentMethod());

        result.put("deliveryIssueReason",
                order.getDeliveryIssueReason());

        result.put("deliveryIssueNotes",
                order.getDeliveryIssueNotes());

        result.put("deliveredAt", order.getDeliveredAt());

        return result;
    }

    /**
     * Lists only the authenticated delivery staff
     * member's assigned delivery orders.
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> assignedDeliveries(
            String email) {

        Staff member = requireStaff(
                email, "DELIVERY", "MANAGE_DELIVERY");

        return orders
                .findByDeliveryStaffIdOrderByRequiredDateAscRequiredTimeAsc(
                        member.getId())
                .stream()
                .filter(order -> "GTA Delivery".equalsIgnoreCase(
                        order.getOrderMethod()))
                .map(this::deliveryView)
                .toList();
    }

    /**
     * Prevents access to another driver's orders.
     */
    private void checkDeliveryAccess(
            Order order, Staff member) {

        if (!"GTA Delivery".equalsIgnoreCase(
                order.getOrderMethod())
                || !Objects.equals(
                        order.getDeliveryStaffId(), member.getId())) {

            throw new SecurityException(
                    "Delivery order unavailable.");
        }
    }

    /**
     * Retrieves an assigned delivery and its status history.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> deliveryDetails(
            Long id, String email) {

        Staff member = requireStaff(
                email, "DELIVERY", "MANAGE_DELIVERY");

        Order order = orders.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Order not found."));

        checkDeliveryAccess(order, member);

        Map<String, Object> result = deliveryView(order);

        result.put("statusHistory",
                orderService.getOrderStatusHistory(id)
                        .stream()
                        .filter(entry -> Set.of(
                                "Out for Delivery",
                                "Delivery Unsuccessful",
                                "Completed")
                                .contains(entry.getNewStatus()))
                        .map(entry -> Map.of(
                                "status", entry.getNewStatus(),
                                "changedAt", entry.getChangedAt()))
                        .toList());

        return result;
    }

    /**
     * Updates delivery progress after validating assignment,
     * payment, preparation and the requested transition.
     *
     * @param id delivery order identifier
     * @param input requested delivery status
     * @param email authenticated delivery staff email
     * @return updated delivery information
     */
    @Transactional
    public Map<String, Object> updateDelivery(
            Long id,
            DeliveryUpdate input,
            String email) {

        Staff member = lockStaff(
                email, "DELIVERY", "MANAGE_DELIVERY");

        Order order = lockedOrder(id);

        checkDeliveryAccess(order, member);

        if (input == null || input.status() == null) {

            throw new IllegalArgumentException(
                    "Delivery status is required.");
        }

        if (terminal(order)
                || !"Paid".equalsIgnoreCase(
                        order.getPaymentStatus())) {

            throw new IllegalArgumentException(
                    "Delivery cannot be updated.");
        }

        String previous = order.getStatus();

        String updated;

        String reason = "Delivery status updated";

        switch (input.status()) {

            case "Out for Delivery" -> {

                if (!"Ready".equalsIgnoreCase(previous)
                        && !"Delivery Unsuccessful"
                                .equalsIgnoreCase(previous)) {

                    throw new IllegalArgumentException(
                            "The order must be ready for delivery.");
                }

                updated = "Out for Delivery";
            }

            case "Delivered" -> {

                if (!"Out for Delivery"
                        .equalsIgnoreCase(previous)) {

                    throw new IllegalArgumentException(
                            "Start delivery before marking delivered.");
                }

                updated = "Completed";

                order.setDeliveredAt(Instant.now());

                order.setDeliveryIssueReason(null);

                order.setDeliveryIssueNotes(null);
            }

            case "Unsuccessful" -> {

                if (!"Out for Delivery"
                        .equalsIgnoreCase(previous)) {

                    throw new IllegalArgumentException(
                            "Start delivery before reporting an issue.");
                }

                if (input.reason() == null
                        || !ISSUE_REASONS.contains(input.reason())
                        || input.notes() == null
                        || input.notes().isBlank()
                        || input.notes().length() > 1000) {

                    throw new IllegalArgumentException(
                            "A valid reason and notes are required.");
                }

                updated = "Delivery Unsuccessful";

                order.setDeliveryIssueReason(input.reason());

                order.setDeliveryIssueNotes(input.notes().trim());

                reason = input.reason() + ": " + input.notes();

                if (reason.length() > 1000) {

                    reason = reason.substring(0, 1000);
                }
            }

            default -> throw new IllegalArgumentException(
                    "Unsupported delivery status.");
        }

        order.setStatus(updated);

        orders.save(order);

        recordHistory(
                order, previous, updated, reason, email);

        return deliveryView(order);
    }

    /**
     * Returns the order information needed by authorized
     * order-taking staff.
     */
    private Map<String, Object> orderView(Order order) {

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("id", order.getId());

        result.put("orderNumber", order.getOrderNumber());

        result.put("customerName",
                order.getFirstName() + " " + order.getLastName());

        result.put("email", order.getEmail());

        result.put("phone", order.getPhone());

        result.put("customerType",
                order.getCustomer() == null
                    ? "Guest" : "Registered");

        result.put("orderType", orderType(order));

        result.put("productName", order.getProductName());

        result.put("quantity", order.getQuantity());

        result.put("icingColor", order.getIcingColor());

        result.put("cookieMessage", order.getCookieMessage());

        result.put("orderMethod", order.getOrderMethod());

        result.put("requiredDate", order.getRequiredDate());

        result.put("requiredTime", order.getRequiredTime());

        result.put("status", order.getStatus());

        result.put("paymentStatus", order.getPaymentStatus());

        result.put("paymentMethod", order.getPaymentMethod());

        result.put("subtotal", order.getSubtotal());

        result.put("deliveryFee", order.getDeliveryFee());

        result.put("hstAmount", order.getHstAmount());

        result.put("totalAmount", order.getTotalAmount());

        result.put("giftOrder", order.isGiftOrder());

        result.put("recipientName", order.getRecipientName());

        result.put("recipientPhone", order.getRecipientPhone());

        result.put("giftMessage", order.getGiftMessage());

        result.put("giftInstructions", order.getGiftInstructions());

        result.put("deliveryAddress", order.getDeliveryStreet());

        result.put("deliveryCity", order.getDeliveryCity());

        result.put("postalCode", order.getDeliveryPostalCode());

        result.put("cancellationReason",
                order.getCancellationReason());

        result.put("cancelledAt", order.getCancelledAt());

        result.put("refundStatus", order.getRefundStatus());

        result.put("refundAmount", order.getRefundAmount());

        result.put("changeEligible",
                orderService.isOrderChangeEligible(order));

        result.putAll(assignmentView(order));

        return result;
    }

    /**
     * Lists customer orders for authorized order-taking staff.
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> customerOrders(
            String email) {

        requireStaff(
                email, "ORDER_TAKING", "MANAGE_ORDERS");

        return orders.findFilteredOrders(null, null, null, null)
                .stream()
                .map(this::orderView)
                .toList();
    }

    /**
     * Retrieves a customer order and its status history.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> customerOrderDetails(
            Long id, String email) {

        requireStaff(
                email, "ORDER_TAKING", "MANAGE_ORDERS");

        Order order = orders.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Order not found."));

        Map<String, Object> result = orderView(order);

        result.put("statusHistory",
                orderService.getOrderStatusHistory(id));

        return result;
    }

    /**
     * Creates a staff-assisted guest pickup order.
     *
     * Reuses existing server-side pricing, inventory,
     * business hours and checkout validation.
     */
    @Transactional
    public Map<String, Object> createPickup(
            AssistedPickup input, String email) {

        Staff member = lockStaff(
                email, "ORDER_TAKING", "MANAGE_ORDERS");

        if (input == null || input.checkoutToken() == null) {

            throw new IllegalArgumentException(
                    "Checkout token is required.");
        }

        String token = "staff-" + member.getId() + "-"
                + UUID.fromString(input.checkoutToken());

        Order order = new Order();

        order.setProductId(input.productId());
        order.setOccasion(input.occasion());
        order.setOrderTakingStaffId(member.getId());

        order.setIcingColor(input.icingColor());


        order.setCookieMessage(input.cookieMessage());

        order.setQuantity(input.quantity());

        order.setRequiredDate(input.requiredDate());

        order.setRequiredTime(input.requiredTime());

        order.setFirstName(input.firstName());

        order.setLastName(input.lastName());

        order.setEmail(input.email());

        order.setPhone(input.phone());

        order.setGiftOrder(input.giftOrder());

        if (input.giftOrder()) {

            order.setRecipientName(input.recipientName());

            order.setRecipientPhone(input.recipientPhone());

            order.setGiftMessage(input.giftMessage());

            order.setGiftInstructions(input.giftInstructions());
        }

        order.setOrderMethod("Pickup");

        Order saved = orderService.createCheckoutOrder(
                order, "PAY_AT_PICKUP", token);

        return orderView(saved);
    }
}