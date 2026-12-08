package com.cookiegram.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.HexFormat;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

import com.cookiegram.model.BulkOrderRequest;
import com.cookiegram.model.Order;
import com.cookiegram.repository.*;

@Service
@RequiredArgsConstructor
public class BulkOrderService {

    private final BulkOrderRequestRepository requests;
    private final CustomerRepository customers;
    private final ProductRepository products;
    private final BusinessSettingsService settings;
    private final ProductIngredientService ingredients;
    private final OrderService orderService;

    public record BulkInput(
            Long productId,
            Integer quantity,
            String occasion,
            String requirements,
            LocalDate requiredDate,
            String requiredTime,
            String orderMethod,
            String contactPhone,
            String deliveryAddress,
            String deliveryUnit,
            String deliveryCity,
            String deliveryProvince,
            String deliveryPostalCode,
            String deliveryInstructions) {
        public BulkInput(Long productId, Integer quantity, String occasion, String requirements,
                         LocalDate requiredDate, String requiredTime, String orderMethod) {
            this(productId, quantity, occasion, requirements, requiredDate, requiredTime,
                    orderMethod, null, null, null, null, null, null, null);
        }
    }

    public record GuestBulkInput(
            Long productId,
            Integer quantity,
            String occasion,
            String requirements,
            LocalDate requiredDate,
            String requiredTime,
            String orderMethod,
            String firstName,
            String lastName,
            String email,
            String phone,
            String contactPhone,
            String deliveryAddress,
            String deliveryUnit,
            String deliveryCity,
            String deliveryProvince,
            String deliveryPostalCode,
            String deliveryInstructions) {
        public GuestBulkInput(Long productId, Integer quantity, String occasion, String requirements,
                              LocalDate requiredDate, String requiredTime, String orderMethod,
                              String firstName, String lastName, String email, String phone) {
            this(productId, quantity, occasion, requirements, requiredDate, requiredTime,
                    orderMethod, firstName, lastName, email, phone, null, null, null, null, null, null, null);
        }
    }

    public record GuestBulkResult(
            CustomerBulkView request,
            String trackingToken) {
    }

    public record ReviewInput(
            String status,
            String ownerNotes) {
    }

    public record CustomerBulkView(
            Long id,
            Long productId,
            int quantity,
            String occasion,
            String requirements,
            LocalDate requiredDate,
            String requiredTime,
            String orderMethod,
            String status,
            Long linkedOrderId,
            String orderNumber,
            String orderStatus,
            String paymentStatus,
            java.math.BigDecimal totalAmount,
            java.math.BigDecimal unitPrice,
            java.math.BigDecimal subtotal,
            java.math.BigDecimal deliveryFee,
            java.math.BigDecimal hstAmount,
            String paymentMethod,
            java.time.Instant paymentDeadline,
            boolean canPay) {
    }

    public CustomerBulkView customerView(BulkOrderRequest r) {

        Order order = r.getLinkedOrderId() == null
                ? null
                : orderService.getOrderById(r.getLinkedOrderId())
                        .orElse(null);

        return new CustomerBulkView(
                r.getId(),
                r.getProductId(),
                r.getQuantity(),
                r.getOccasion(),
                r.getRequirements(),
                r.getRequiredDate(),
                r.getRequiredTime(),
                r.getOrderMethod(),
                effectiveStatus(r, order),
                r.getLinkedOrderId(),
                order == null ? null : order.getOrderNumber(),
                order == null ? null : order.getStatus(),
                order == null ? null : order.getPaymentStatus(),
                order == null ? null : order.getTotalAmount(),
                order == null ? null : order.getUnitPrice(),
                order == null ? null : order.getSubtotal(),
                order == null ? null : order.getDeliveryFee(),
                order == null ? null : order.getHstAmount(),
                order == null ? null : order.getPaymentMethod(),
                order != null && "Online Card".equals(order.getPaymentMethod()) ? paymentDeadline(r) : null,
                order != null && "Awaiting Payment".equals(order.getStatus())
                        && "Online Card".equals(order.getPaymentMethod())
                        && "Payment Pending".equals(order.getPaymentStatus())
                        && (order.getStripeSessionId() != null || (paymentDeadline(r) != null
                            && paymentDeadline(r).isAfter(java.time.Instant.now().plusSeconds(1860)))));
    }

    private String effectiveStatus(BulkOrderRequest request, Order order) {
        if (order == null) return request.getStatus();
        if ("Cancelled".equals(order.getStatus()) || "Payment Cancelled".equals(order.getStatus())) return "Cancelled";
        if ("Paid".equals(order.getPaymentStatus()) || "Pay at Pickup".equals(order.getPaymentMethod())) {
            return "Confirmed";
        }
        return "Approved";
    }

    private java.time.Instant paymentDeadline(BulkOrderRequest request) {
        if (request.getPaymentDeadline() != null) return request.getPaymentDeadline();
        if (request.getApprovedAt() == null) return null;
        java.time.Instant deadline = request.getApprovedAt().plusSeconds(86400);
        var config = settings.getSettings();
        java.time.Instant latestPayment = java.time.ZonedDateTime.of(request.getRequiredDate(),
                parseTime(request.getRequiredTime()), java.time.ZoneId.of(config.getTimeZone()))
                .minusMinutes(config.getPreparationMinutes()).toInstant();
        return deadline.isBefore(latestPayment) ? deadline : latestPayment;
    }

    @Transactional
    public OrderService.BulkPaymentResult startCustomerPayment(Long id, String email) {
        BulkOrderRequest request = requests.findByIdForUpdate(id)
                .orElseThrow(() -> new SecurityException("Bulk request unavailable."));
        if (!java.util.Objects.equals(request.getCustomerId(), customerId(email))) {
            throw new SecurityException("Bulk request unavailable.");
        }
        return startPayment(request);
    }

    @Transactional
    public OrderService.BulkPaymentResult startGuestPayment(Long id, String token) {
        CustomerBulkView tracked = trackGuest(token == null ? null : token.trim());
        if (!java.util.Objects.equals(id, tracked.id())) {
            throw new SecurityException("Bulk request unavailable.");
        }
        BulkOrderRequest request = requests.findByIdForUpdate(id)
                .orElseThrow(() -> new SecurityException("Bulk request unavailable."));
        return startPayment(request);
    }

    private OrderService.BulkPaymentResult startPayment(BulkOrderRequest request) {
        if (request.getLinkedOrderId() == null) {
            throw new IllegalArgumentException("This request has not been approved.");
        }
        return orderService.startApprovedBulkPayment(request.getLinkedOrderId(), paymentDeadline(request));
    }

    @org.springframework.scheduling.annotation.Scheduled(initialDelay = 60000, fixedDelay = 300000)
    @Transactional
    public void expireUnstartedPayments() {
        for (BulkOrderRequest candidate : requests.findByStatus("Approved")) {
            BulkOrderRequest request = requests.findByIdForUpdate(candidate.getId()).orElse(null);
            if (request == null || request.getLinkedOrderId() == null) continue;
            Order order = orderService.getOrderById(request.getLinkedOrderId()).orElse(null);
            if (order == null) continue;
            String status = effectiveStatus(request, order);
            if (!"Approved".equals(status)) {
                request.setStatus(status);
                requests.save(request);
            } else if (paymentDeadline(request) != null
                    && !paymentDeadline(request).isAfter(java.time.Instant.now())
                    && orderService.expireUnstartedBulkPayment(request.getLinkedOrderId())) {
                request.setStatus("Cancelled");
                requests.save(request);
            }
        }
    }

    public record Availability(
            boolean productAndStockAvailable,
            boolean scheduleAvailable) {
    }

    private BulkOrderRequest prepareRequest(BulkInput i) {

        if (i == null || i.productId() == null || i.quantity() == null) {
            throw new IllegalArgumentException(
                    "Product and bulk quantity are required.");
        }

        products.findByIdAndArchivedFalse(i.productId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Product unavailable."));

        if (!"Pickup".equals(i.orderMethod()) && !"GTA Delivery".equals(i.orderMethod())) {
            throw new IllegalArgumentException(
                    "Please select Pickup or GTA Delivery.");
        }

        LocalTime time = parseTime(i.requiredTime());

        settings.validateNewBulkOrder(
                i.quantity(), i.requiredDate(), time, i.orderMethod());

        BulkOrderRequest r = new BulkOrderRequest();

        r.setProductId(i.productId());
        r.setQuantity(i.quantity());
        r.setOccasion(required(i.occasion(), 150));
        r.setRequirements(required(i.requirements(), 4000));
        r.setRequiredDate(i.requiredDate());
        r.setRequiredTime(
                time.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")));
        r.setOrderMethod(i.orderMethod());
        r.setStatus("Pending");
        if ("GTA Delivery".equals(i.orderMethod())) {
            String address = required(i.deliveryAddress(), 255);
            String unit = optional(i.deliveryUnit(), 50);
            String city = required(i.deliveryCity(), 100);
            String province = required(i.deliveryProvince(), 50);
            String postal = DeliveryAddressValidator.validate(address, unit, city, province,
                    required(i.deliveryPostalCode(), 10));
            r.setContactPhone(validatePhone(i.contactPhone()));
            r.setDeliveryAddress(address);
            r.setDeliveryUnit(unit);
            r.setDeliveryCity(city);
            r.setDeliveryProvince(province);
            r.setDeliveryPostalCode(postal);
            r.setDeliveryInstructions(optional(i.deliveryInstructions(), 1000));
        }

        return r;
    }

    @Transactional
    public BulkOrderRequest submit(String email, BulkInput i) {

        BulkOrderRequest r = prepareRequest(i);

        r.setCustomerId(customerId(email));

        return requests.save(r);
    }

    @Transactional
    public GuestBulkResult submitGuest(GuestBulkInput i) {

        if (i == null) {
            throw new IllegalArgumentException(
                    "Bulk order information is required.");
        }

        BulkOrderRequest r = prepareRequest(
                new BulkInput(
                        i.productId(),
                        i.quantity(),
                        i.occasion(),
                        i.requirements(),
                        i.requiredDate(),
                        i.requiredTime(),
                        i.orderMethod(),
                        i.phone(), i.deliveryAddress(), i.deliveryUnit(), i.deliveryCity(),
                        i.deliveryProvince(), i.deliveryPostalCode(), i.deliveryInstructions()));

        String firstName = required(i.firstName(), 60);
        String lastName = required(i.lastName(), 60);
        String email = required(i.email(), 254);
        String phone = validatePhone(i.phone());

        if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {

            throw new IllegalArgumentException(
                    "Please enter a valid email address.");
        }

        String token = UUID.randomUUID().toString()
                + UUID.randomUUID().toString();

        r.setCustomerId(null);
        r.setGuestFirstName(firstName);
        r.setGuestLastName(lastName);
        r.setGuestEmail(email);
        r.setGuestPhone(phone);
        r.setGuestTrackingTokenHash(hashToken(token));

        BulkOrderRequest saved = requests.save(r);

        return new GuestBulkResult(
                customerView(saved),
                token);
    }

    @Transactional(readOnly = true)
    public CustomerBulkView trackGuest(String token) {

        if (token == null || token.length() != 72) {

            throw new IllegalArgumentException(
                    "Please enter a valid tracking code.");
        }

        BulkOrderRequest r = requests
                .findByGuestTrackingTokenHashAndCustomerIdIsNull(
                        hashToken(token))
                .orElseThrow(() -> new IllegalArgumentException(
                        "Bulk request not found. Check your tracking code."));

        return customerView(r);
    }

    private static String hashToken(String token) {

        try {

            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            return HexFormat.of().formatHex(
                    digest.digest(
                            token.getBytes(StandardCharsets.UTF_8)));

        } catch (java.security.NoSuchAlgorithmException e) {

            throw new IllegalStateException(
                    "Tracking is currently unavailable.", e);
        }
    }

    @Transactional(readOnly = true)
    public List<BulkOrderRequest> list() {

        return requests.findAll().stream().map(request -> {
            BulkOrderRequest view = new BulkOrderRequest();
            org.springframework.beans.BeanUtils.copyProperties(request, view);
            if (request.getLinkedOrderId() != null) {
                orderService.getOrderById(request.getLinkedOrderId())
                        .ifPresent(order -> view.setStatus(effectiveStatus(request, order)));
            }
            return view;
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<BulkOrderRequest> customerList(String email) {

        return requests.findByCustomerIdOrderByIdDesc(
                customerId(email));
    }

    @Transactional(readOnly = true)
    public Availability availability(Long id) {

        BulkOrderRequest r = find(id);

        boolean schedule;
        try {
            settings.validateNewBulkOrder(r.getQuantity(), r.getRequiredDate(),
                    parseTime(r.getRequiredTime()), r.getOrderMethod());
            schedule = true;
        } catch (IllegalArgumentException ex) {
            schedule = false;
        }
        return new Availability(ingredients.isProductOrderable(r.getProductId(), r.getQuantity()), schedule);
    }

    @Transactional
    public BulkOrderRequest review(Long id, ReviewInput i) {

        BulkOrderRequest r = requests.findByIdForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Bulk request not found."));

        if (r.getLinkedOrderId() != null
                || Set.of("Declined", "Cancelled")
                        .contains(r.getStatus())) {

            throw new IllegalArgumentException(
                    "Request is closed.");
        }

        if (i == null
                || i.status() == null
                || !Set.of(
                        "Pending",
                        "Under Review",
                        "Adjustments Requested",
                        "Declined",
                        "Cancelled")
                        .contains(i.status())) {

            throw new IllegalArgumentException(
                    "Please select a valid review status.");
        }

        r.setStatus(i.status());
        r.setOwnerNotes(required(i.ownerNotes(), 2000));

        return requests.save(r);
    }

    private BulkOrderRequest find(Long id) {

        return requests.findById(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Bulk request not found."));
    }

    private Long customerId(String email) {

        if (email == null || email.isBlank()) {

            throw new SecurityException(
                    "Customer authentication is required.");
        }

        return customers.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new SecurityException(
                        "Account unavailable."))
                .getId();
    }

    private static LocalTime parseTime(String s) {

        try {

            LocalTime time = LocalTime.parse(s);

            if (time.getSecond() != 0 || time.getNano() != 0) {
                throw new IllegalArgumentException();
            }

            return time;

        } catch (RuntimeException e) {

            throw new IllegalArgumentException(
                    "Invalid fulfilment time.");
        }
    }

    private static String required(String s, int max) {

        if (s == null
                || s.isBlank()
                || s.trim().length() > max) {

            throw new IllegalArgumentException(
                    "Required field missing or too long.");
        }

        return s.trim();
    }

    private static String optional(String value, int max) {
        if (value == null || value.isBlank()) return "";
        return required(value, max);
    }

    private static String validatePhone(String phone) {

        if (phone == null
                || phone.length() > 30
                || !phone.matches("[0-9() +.\\-]+")) {

            throw new IllegalArgumentException(
                    "Please enter a valid 10-digit phone number.");
        }

        String normalized = phone.replaceAll("\\D", "");

        if (normalized.length() != 10) {

            throw new IllegalArgumentException(
                    "Please enter a valid 10-digit phone number.");
        }

        return normalized;
    }

    public record ConfirmInput(
            String icingColor,
            String cookieMessage,
            String phone,
            String ownerNotes,
            String paymentMethod) {
        public ConfirmInput(String icingColor, String cookieMessage, String phone, String ownerNotes) {
            this(icingColor, cookieMessage, phone, ownerNotes, null);
        }
    }

    @Transactional
    public BulkOrderRequest confirmPickup(
            Long id,
            ConfirmInput input) {

        BulkOrderRequest r = requests.findByIdForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Bulk request not found."));

        if (r.getLinkedOrderId() != null) {
            return r;
        }

        if (input == null
                || !Set.of("Pending", "Under Review")
                        .contains(r.getStatus())
                || !("Pickup".equals(r.getOrderMethod()) || "GTA Delivery".equals(r.getOrderMethod()))) {

            throw new IllegalArgumentException(
                    "Only eligible bulk requests can be confirmed.");
        }

        String notes = required(input.ownerNotes(), 2000);

        var p = products.findByIdAndArchivedFalse(r.getProductId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Product unavailable."));

        Order o = new Order();

        if (r.getCustomerId() != null) {

            var c = customers.findById(r.getCustomerId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Customer unavailable."));

            o.setCustomer(c);
            o.setFirstName(c.getFirstName());
            o.setLastName(c.getLastName());
            o.setEmail(c.getEmail());
            o.setPhone(validatePhone("GTA Delivery".equals(r.getOrderMethod())
                    ? r.getContactPhone() : input.phone()));

        } else {

            o.setCustomer(null);
            o.setFirstName(r.getGuestFirstName());
            o.setLastName(r.getGuestLastName());
            o.setEmail(r.getGuestEmail());
            o.setPhone(validatePhone(r.getGuestPhone()));
        }

        o.setProductId(p.getId());
        o.setProductName(p.getName());
        o.setOccasion(r.getOccasion());
        o.setQuantity(r.getQuantity());
        o.setIcingColor(input.icingColor());
        o.setCookieMessage(input.cookieMessage());
        o.setOrderMethod(r.getOrderMethod());
        boolean delivery = "GTA Delivery".equals(r.getOrderMethod());
        if (delivery) {
            o.setDeliveryStreet(r.getDeliveryAddress());
            o.setDeliveryUnit(r.getDeliveryUnit());
            o.setDeliveryCity(r.getDeliveryCity());
            o.setDeliveryProvince(r.getDeliveryProvince());
            o.setDeliveryPostalCode(r.getDeliveryPostalCode());
            o.setDeliveryInstructions(r.getDeliveryInstructions());
        }
        o.setRequiredDate(r.getRequiredDate());
        o.setRequiredTime(r.getRequiredTime());

        String method = input.paymentMethod() == null
                ? (delivery ? "ONLINE_CARD" : "PAY_AT_PICKUP") : input.paymentMethod();
        o = orderService.createApprovedBulkOrder(o, "bulk-request-" + id, method);

        r.setLinkedOrderId(o.getId());
        boolean online = "Online Card".equals(o.getPaymentMethod());
        r.setStatus(online ? "Approved" : "Confirmed");
        r.setApprovedAt(java.time.Instant.now());
        if (online) {
            r.setPaymentDeadline(paymentDeadline(r));
        }
        r.setOwnerNotes(notes);

        return requests.save(r);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> linkedStatus(Long id) {

        BulkOrderRequest r = find(id);

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("requestStatus", r.getStatus());
        result.put("linkedOrderId", r.getLinkedOrderId());

        if (r.getLinkedOrderId() != null) {

            orderService.getOrderById(r.getLinkedOrderId())
                    .ifPresent(o -> {

                        result.put("requestStatus", effectiveStatus(r, o));
                        result.put("orderNumber", o.getOrderNumber());
                        result.put("orderStatus", o.getStatus());
                        result.put("paymentStatus", o.getPaymentStatus());
                        result.put("totalAmount", o.getTotalAmount());
                    });
        }

        return result;
    }
}