package com.cookiegram.controller;

import java.time.LocalDate;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.math.BigDecimal;
import java.security.Principal;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.security.web.csrf.CsrfToken;

import com.cookiegram.model.Order;
import com.cookiegram.service.OrderService;
import com.cookiegram.service.CustomerService;
import com.cookiegram.service.PaymentService;
import com.cookiegram.service.BusinessSettingsService;
import com.cookiegram.service.BakerPreparationService;

import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;

import jakarta.servlet.http.HttpSession;

@Controller
public class OrderController {

    private final OrderService orderService;
    private final CustomerService customerService;
    private final PaymentService paymentService;
    private final BusinessSettingsService businessSettingsService;
    private final BakerPreparationService bakerPreparationService;

    public OrderController(
            OrderService orderService,
            CustomerService customerService,
            PaymentService paymentService,
            BusinessSettingsService businessSettingsService,
            BakerPreparationService bakerPreparationService) {

        this.orderService = orderService;
        this.customerService = customerService;
        this.paymentService = paymentService;
        this.businessSettingsService = businessSettingsService;
        this.bakerPreparationService = bakerPreparationService;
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
    public String orderConfirmationPage(
            @RequestParam("orderNumber") String orderNumber,
            Model model,
            Principal principal,
            HttpSession browserSession) {

        return orderService.getOrderByOrderNumber(orderNumber)
                .filter(order -> canAccessOrder(
                        order, principal, browserSession))
                .map(order -> {
                    model.addAttribute("order", order);
                    model.addAttribute("confirmationBackUrl", order.getQuantity() > 12
                            ? (order.getCustomer() == null ? "/bulk-orders" : "/customer/bulk-orders")
                            : (order.getCustomer() == null ? "/" : "/customer/order?id=" + order.getId()));
                    boolean confirmed = !"Cancelled".equalsIgnoreCase(order.getStatus())
                            && !"Payment Cancelled".equalsIgnoreCase(order.getStatus())
                            && ("Pay at Pickup".equalsIgnoreCase(order.getPaymentMethod())
                                || "Paid".equalsIgnoreCase(order.getPaymentStatus()));
                    model.addAttribute("checkoutTokenToClear", confirmed
                            ? browserSession.getAttribute("cookiegram.checkout.token." + order.getId())
                            : null);
                    return "order-confirmation";
                }).orElse("redirect:/");
    }


    @GetMapping("/owner")
    public String ownerDashboard(
            @RequestParam(value = "status", defaultValue = "") String status,
            @RequestParam(value = "orderMethod", defaultValue = "") String orderMethod,
            @RequestParam(value = "requiredDate", required = false) LocalDate requiredDate,
            @RequestParam(value = "orderNumber", defaultValue = "") String orderNumber,
            Model model) {

        List<Order> orders = orderService.getFilteredOrders(
                status, orderMethod, requiredDate, orderNumber);

        model.addAttribute("orders", orders);
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("selectedStatus", status);
        model.addAttribute("selectedOrderMethod", orderMethod);
        model.addAttribute("selectedDate", requiredDate);
        model.addAttribute("searchedOrderNumber", orderNumber);

        return "owner";
    }

    @GetMapping("/owner/order")
    public String ownerOrder(
            @RequestParam("id") Long id,
            Model model) {

        return orderService.getOrderById(id).map(order -> {

            model.addAttribute("order", order);

            model.addAttribute(
                    "statusHistory",
                    orderService.getOrderStatusHistory(id));

            return "owner-order";

        }).orElse("redirect:/owner");
    }

    @GetMapping("/owner/order/status")
    public String ownerOrderStatus(
            @RequestParam("id") Long id,
            Model model) {

        return orderService.getOrderById(id).map(order -> {

            model.addAttribute("order", order);

            return "owner-order-status";

        }).orElse("redirect:/owner");
    }

    @PostMapping("/owner/order/status")
    public String updateOwnerOrderStatus(
            @RequestParam("id") Long id,
            @RequestParam("orderStatus") String orderStatus,
            RedirectAttributes redirectAttributes) {

        try {

            orderService.updateOrderStatus(id, orderStatus);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Order status updated successfully.");

            return "redirect:/owner/order?id=" + id;

        } catch (IllegalArgumentException ex) {

            redirectAttributes.addFlashAttribute(
                    "errorMessage", ex.getMessage());

            return "redirect:/owner/order/status?id=" + id;
        }
    }

    @GetMapping("/baker")
    public String bakerDashboard(
            @RequestParam(value = "status", defaultValue = "") String status,
            @RequestParam(value = "orderMethod", defaultValue = "") String orderMethod,
            @RequestParam(value = "requiredDate", required = false) LocalDate requiredDate,
            @RequestParam(value = "orderNumber", defaultValue = "") String orderNumber,
            Principal principal,
            Model model) {

        List<Order> orders = bakerPreparationService.list(
                principal,
                status,
                orderMethod,
                requiredDate,
                orderNumber);

        model.addAttribute("orders", orders);
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("selectedStatus", status);
        model.addAttribute("selectedOrderMethod", orderMethod);
        model.addAttribute("selectedDate", requiredDate);
        model.addAttribute("searchedOrderNumber", orderNumber);

        return "baker";
    }

    @GetMapping("/baker/order")
    public String bakerOrder(
            @RequestParam("id") Long id,
            Principal principal,
            Model model) {

        Order order = bakerPreparationService.details(
                principal, id);

        model.addAttribute("order", order);

        model.addAttribute(
                "statusHistory",
                orderService.getOrderStatusHistory(id));

        return "baker-order";
    }

    @GetMapping("/baker/order/status")
    public String bakerOrderStatus(
            @RequestParam("id") Long id,
            Principal principal,
            Model model) {

        Order order = bakerPreparationService.details(
                principal, id);

        model.addAttribute("order", order);

        return "baker-order-status";
    }

    @PostMapping("/baker/order/status")
    public String updateBakerOrderStatus(
            @RequestParam("id") Long id,
            @RequestParam("orderStatus") String orderStatus,
            Principal principal,
            RedirectAttributes redirectAttributes) {

        try {

            bakerPreparationService.update(
                    principal, id, orderStatus);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Order status updated successfully.");

            return "redirect:/baker/order?id=" + id;

        } catch (IllegalArgumentException ex) {

            redirectAttributes.addFlashAttribute(
                    "errorMessage", ex.getMessage());

            return "redirect:/baker/order/status?id=" + id;
        }
    }

    @PostMapping("/guest/order")
    public String submitGuestOrder(
            @RequestParam(value = "productId", required = false) Long productId,
            @RequestParam(value = "occasion", required = false) String occasion,
            @RequestParam(value = "productName", required = false) String productName,
            @RequestParam("icingColor") String icingColor,
            @RequestParam("cookieMessage") String cookieMessage,
            @RequestParam("quantity") int quantity,
            @RequestParam("orderMethod") String orderMethod,
            @RequestParam("requiredDate") String requiredDate,
            @RequestParam(value = "requiredTime", defaultValue = "Not specified") String requiredTime,
            @RequestParam("firstName") String firstName,
            @RequestParam("lastName") String lastName,
            @RequestParam("email") String email,
            @RequestParam("phone") String phone,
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
            Principal principal,
            HttpSession browserSession) {

        Order order = new Order();

        order.setProductId(productId);
        order.setOccasion(occasion);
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

        order.setDeliveryStreet(deliveryStreet);
        order.setDeliveryUnit(deliveryUnit);
        order.setDeliveryCity(deliveryCity);
        order.setDeliveryProvince(deliveryProvince);
        order.setDeliveryPostalCode(deliveryPostalCode);

        order.setGiftOrder(giftOrder);
        order.setRecipientName(recipientName);
        order.setRecipientPhone(recipientPhone);
        order.setGiftMessage(giftMessage);
        order.setGiftInstructions(giftInstructions);

        if (principal != null) {

            customerService.findByEmail(principal.getName())
                    .ifPresent(order::setCustomer);
        }

        if (checkoutToken == null || checkoutToken.isBlank()) {


            checkoutToken = UUID.randomUUID().toString();
        }

        String rawCheckoutToken = checkoutToken;
        checkoutToken = scopedCheckoutToken(
                browserSession, checkoutToken, principal);

        Order savedOrder;

        try {

            savedOrder = orderService.createCheckoutOrder(
                    order, paymentMethod, checkoutToken);


        } catch (IllegalArgumentException exception) {

            return "redirect:/order-review?validationError=true";
        } catch (IllegalStateException | org.springframework.dao.DataIntegrityViolationException exception) {
            return "redirect:/order-review?checkoutConflict=true";
        }

        browserSession.setAttribute(
                "cookiegram.checkout.token." + savedOrder.getId(), rawCheckoutToken);

        if (savedOrder.getCustomer() == null) {

            browserSession.setAttribute(
                    "cookiegram.guest.order." + savedOrder.getId(),
                    Boolean.TRUE);
        }

        if ("Cancelled".equalsIgnoreCase(savedOrder.getStatus())
                || "Payment Cancelled".equalsIgnoreCase(
                        savedOrder.getStatus())) {

            return "redirect:/order-review?paymentError=true";
        }

        if ("Pay at Pickup".equalsIgnoreCase(
                savedOrder.getPaymentMethod())) {

            return "redirect:/order-confirmation?orderNumber="
                    + savedOrder.getOrderNumber();
        }

        try {

            Session session;

            if (savedOrder.getStripeSessionId() != null
                    && !savedOrder.getStripeSessionId().isBlank()) {

                session = paymentService.retrieveSession(
                        savedOrder.getStripeSessionId());

                if (paymentService.isPaymentSuccessful(session)) {

                    orderService.markPaymentPaid(session.getId());

                    return "redirect:/order-confirmation?orderNumber="
                    + savedOrder.getOrderNumber();
        }

        if (!"open".equalsIgnoreCase(session.getStatus())) {
            if ("expired".equalsIgnoreCase(session.getStatus())
                    && "unpaid".equalsIgnoreCase(session.getPaymentStatus())) {
                orderService.releaseExpiredPayment(savedOrder.getId());
                return "redirect:/order-review?checkoutExpired=true";
            }
            return "redirect:/order-review?paymentError=true";
        }

    } else {

                session = paymentService.createCheckoutSession(
                        savedOrder);
            }

            orderService.saveStripeSession(
                    savedOrder.getId(), session.getId());

            return "redirect:" + session.getUrl();

        } catch (StripeException | IllegalStateException exception) {

            return "redirect:/order-review?paymentError=true";
        }
    }

    @GetMapping("/payment/success")
    public String paymentSuccess(
            @RequestParam("session_id") String sessionId,
            Principal principal,
            HttpSession browserSession) {

        String fallback = orderService.getOrderByStripeSessionId(sessionId)
                .filter(order -> canAccessOrder(order, principal, browserSession))
                .filter(order -> order.getCheckoutToken() != null
                        && order.getCheckoutToken().startsWith("bulk-request-"))
                .map(order -> order.getCustomer() == null
                        ? "redirect:/bulk-orders?paymentError=true"
                        : "redirect:/customer/bulk-orders?paymentError=true")
                .orElse("redirect:/order-review?paymentError=true");
        try {
            Session session = paymentService.retrieveSession(sessionId);
            if (!paymentService.isPaymentSuccessful(session)) {
                return fallback;
            }
            return orderService.markPaymentPaid(sessionId)
                    .map(order -> "redirect:/order-confirmation?orderNumber=" + order.getOrderNumber())
                    .orElse(fallback);
        } catch (StripeException | IllegalStateException exception) {
            return fallback;
        }
    }

    @GetMapping("/payment/cancel")
    public String paymentCancel(
            @RequestParam("orderNumber") String orderNumber,
            @RequestParam(defaultValue = "false") boolean changedOrder,
            Principal principal,
            HttpSession session) {

        return orderService.getOrderByOrderNumber(orderNumber)
                .filter(order -> canAccessOrder(order, principal, session))
                .map(order -> {
                    if (order.getCheckoutToken() != null && order.getCheckoutToken().startsWith("bulk-request-")) {
                        return order.getCustomer() == null
                                ? "redirect:/bulk-orders?paymentCancelled=true"
                                : "redirect:/customer/bulk-orders?paymentCancelled=true";
                    }
                    if (changedOrder || Boolean.TRUE.equals(order.getPickupOnlinePaymentPending())) {
                        return "redirect:/order-confirmation?orderNumber=" + order.getOrderNumber();
                    }
                    return "redirect:/order-review?paymentCancelled=true";
                })
                .orElse("redirect:/order-review?paymentCancelled=true");
    }
    
    @PostMapping("/payment/changed-order")
    public String manageChangedOrderPayment(
            @RequestParam("orderNumber") String orderNumber,
            @RequestParam("action") String action,
            @RequestParam("stripeSessionId") String stripeSessionId,
            Principal principal,
            HttpSession session,
            RedirectAttributes redirect) {

        Order order = requireManagedOrder(
                orderNumber, principal, session);

        try {

            if (!"resume".equals(action) && !"pickup".equals(action)) {
                throw new IllegalArgumentException("Invalid payment action.");
            }

            String checkoutUrl = orderService.handlePickupConversion(
                    order.getId(),
                    "pickup".equals(action),
                    stripeSessionId);

            if (checkoutUrl != null) {
                return "redirect:" + checkoutUrl;
            }

        } catch (IllegalStateException | IllegalArgumentException ex) {

            redirect.addFlashAttribute(
                    "paymentConversionError",
                    ex.getMessage());
        }

        redirect.addAttribute("orderNumber", orderNumber);

        return "redirect:/order-confirmation";
    }

    public record CancellationRequest(
            String reason,
            String comments) {
    }

    @PostMapping("/customer/api/orders/cancel")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> cancelCustomerOrder(
            @RequestParam("id") Long id,
            @RequestBody CancellationRequest request) {

        try {

            Order order = orderService.cancelCustomerPickupOrder(
                    id, request.reason(), request.comments());

            if (order.getRefundAmount() != null
                    && order.getRefundAmount().signum() > 0) {

                order = orderService.processCustomerCancellationRefund(id);
            }

            return ResponseEntity.ok(Map.of(
                    "message", "Order cancelled successfully.",
                    "orderId", order.getId(),
                    "orderNumber", order.getOrderNumber(),
                    "status", order.getStatus(),
                    "paymentStatus", order.getPaymentStatus(),
                    "refundAmount", order.getRefundAmount(),
                    "refundStatus", order.getRefundStatus()));

        } catch (SecurityException ex) {

            return ResponseEntity.status(403)
                    .body(Map.of("message", ex.getMessage()));

        } catch (IllegalArgumentException ex) {

            return ResponseEntity.badRequest()
                    .body(Map.of("message", ex.getMessage()));

        } catch (IllegalStateException ex) {

            return ResponseEntity.status(409).body(Map.of(
                    "message",
                    "Cancellation could not be completed. "
                    + "Please contact customer support."));
        }
    }

    @GetMapping("/customer/api/csrf")
    @ResponseBody
    public Map<String, String> getCustomerCsrfToken(
            CsrfToken csrfToken) {

        return Map.of(
                "headerName", csrfToken.getHeaderName(),
                "parameterName", csrfToken.getParameterName(),
                "token", csrfToken.getToken());
    }

    private Map<String, Object> toPaymentDetails(Order order) {

        Map<String, Object> result =
                new java.util.LinkedHashMap<>();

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

        result.put("customerName",
                Objects.toString(order.getFirstName(), "")
                + " "
                + Objects.toString(order.getLastName(), ""));

        result.put("orderType",
                order.getQuantity() > 12
                    ? "Bulk"
                    : order.isGiftOrder() ? "Gift" : "Standard");

        result.put("orderMethod", order.getOrderMethod());

        result.put("paymentDate", order.getPaymentRecordedAt());

        boolean paid =
                "Paid".equalsIgnoreCase(order.getPaymentStatus())
                || "Refunded".equalsIgnoreCase(order.getPaymentStatus());

        result.put("actualAmountPaid",
                paid ? order.getTotalAmount() : BigDecimal.ZERO);

        return result;
    }

    @GetMapping("/owner/api/payments")
    @ResponseBody
    public List<Map<String, Object>> getOwnerPayments(
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String paymentMethod) {

        return orderService.getPaymentOrders(
                paymentStatus, paymentMethod)
                .stream()
                .map(this::toPaymentDetails)
                .toList();
    }

    @GetMapping("/owner/api/payments/summary")
    @ResponseBody
    public Map<String, Object> getOwnerPaymentSummary() {

        return orderService.getPaymentSummary();
    }

    @GetMapping("/owner/api/payments/details")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getOwnerPaymentDetails(
            @RequestParam("id") Long id) {

        return orderService.getOrderById(id)
                .map(this::toPaymentDetails)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    public record PickupPaymentRequest(BigDecimal amount) {
    }

    @PostMapping("/owner/api/payments/record-pickup")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> recordOwnerPickupPayment(
            @RequestParam("id") Long id,
            @RequestBody PickupPaymentRequest request) {

        try {

            return ResponseEntity.ok(toPaymentDetails(
                    orderService.recordPickupPayment(
                            id, request.amount())));

        } catch (IllegalArgumentException ex) {

            return ResponseEntity.badRequest()
                    .body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/owner/api/payments/refresh-refund")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> refreshOwnerRefund(
            @RequestParam("id") Long id) {

        try {

            return ResponseEntity.ok(toPaymentDetails(
                    orderService.refreshRefundStatus(id)));

        } catch (IllegalArgumentException ex) {

            return ResponseEntity.badRequest()
                    .body(Map.of("message", ex.getMessage()));

        } catch (IllegalStateException ex) {

            return ResponseEntity.status(409)
                    .body(Map.of("message", ex.getMessage()));
        }
    }

    @GetMapping("/owner/payment-management")
    public String paymentManagementPage() {

        return "owner-payment-management";
    }

    @GetMapping("/owner/payment-status")
    public String paymentStatusPage() {

        return "owner-payment-status";
    }

    private String scopedCheckoutToken(
            HttpSession session,
            String supplied,
            Principal principal) {

        String nonce;

        synchronized (session) {

            nonce = (String) session.getAttribute(
                    "cookiegram.checkout.nonce");

            if (nonce == null) {

                nonce = UUID.randomUUID().toString();

                session.setAttribute(
                        "cookiegram.checkout.nonce", nonce);
            }
        }

        try {

            String material = nonce + ":"
                    + (principal == null
                        ? "guest" : principal.getName())
                    + ":" + supplied;

            byte[] digest = java.security.MessageDigest
                    .getInstance("SHA-256")
                    .digest(material.getBytes(
                            java.nio.charset.StandardCharsets.UTF_8));

            return java.util.HexFormat.of().formatHex(digest);

        } catch (java.security.NoSuchAlgorithmException e) {

            throw new IllegalStateException(
                    "Checkout token generation failed.", e);
        }
    }

    private boolean canAccessOrder(
            Order order,
            Principal principal,
            HttpSession session) {

        if (order.getCustomer() != null) {

            return principal != null
                    && orderService.getCustomerOrderById(
                            order.getId(),
                            principal.getName()).isPresent();
        }

        return Boolean.TRUE.equals(session.getAttribute(
                "cookiegram.guest.order." + order.getId()));
    }

    private Order guestOrder(
            Long id,
            HttpSession session) {

        if (!Boolean.TRUE.equals(session.getAttribute(
                "cookiegram.guest.order." + id))) {

            throw new SecurityException("Order unavailable.");
        }

        return orderService.getOrderById(id)
                .filter(o -> o.getCustomer() == null)
                .orElseThrow(() ->
                        new SecurityException("Order unavailable."));
    }

    private Map<String, Object> managementDetails(Order order) {

        Map<String, Object> result = toPaymentDetails(order);

        result.put("orderChangeEligible",
                orderService.isOrderChangeEligible(order));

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

    @GetMapping("/customer/api/orders/details")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> customerManagementDetails(
            @RequestParam Long id,
            Principal p) {

        return orderService.getCustomerOrderById(id, p.getName())
                .map(this::managementDetails)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/guest/api/orders/details")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> guestManagementDetails(
            @RequestParam Long id,
            HttpSession session) {

        try {

            return ResponseEntity.ok(
                    managementDetails(guestOrder(id, session)));

        } catch (SecurityException e) {

            return ResponseEntity.status(403)
                    .body(Map.of("message", "Order unavailable."));
        }
    }

    @GetMapping("/guest/api/csrf")
    @ResponseBody
    public Map<String, String> guestCsrf(CsrfToken token) {

        return getCustomerCsrfToken(token);
    }

    @PostMapping("/guest/api/orders/cancel")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> cancelGuestOrder(
            @RequestParam Long id,
            @RequestBody CancellationRequest request,
            HttpSession session) {

        try {

            guestOrder(id, session);

            Order o = orderService.cancelGuestOrder(
                    id, request.reason(), request.comments());

            if (o.getRefundAmount() != null
                    && o.getRefundAmount().signum() > 0) {

                o = orderService.processGuestCancellationRefund(id);
            }

            return ResponseEntity.ok(managementDetails(o));

        } catch (SecurityException e) {

            return ResponseEntity.status(403)
                    .body(Map.of("message", "Order unavailable."));

        } catch (IllegalArgumentException e) {

            return ResponseEntity.badRequest()
                    .body(Map.of("message", e.getMessage()));

        } catch (IllegalStateException e) {

            return ResponseEntity.status(409).body(Map.of(
                    "message",
                    "Cancellation requires payment or inventory review."));
        }
    }

    @PostMapping("/customer/api/orders/change")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> changeCustomerOrder(
            @RequestParam Long id,
            @RequestBody OrderService.OrderChangeRequest input) {

        try {

            return ResponseEntity.ok(managementDetails(
                    orderService.changeCustomerOrder(id, input)));

        } catch (SecurityException e) {

            return ResponseEntity.status(403)
                    .body(Map.of("message", "Order unavailable."));

        } catch (IllegalArgumentException e) {

            return ResponseEntity.badRequest()
                    .body(Map.of("message", e.getMessage()));

        } catch (IllegalStateException e) {

            return ResponseEntity.status(409)
                    .body(Map.of("message", "Order change requires review."));
        }
    }

    @PostMapping("/guest/api/orders/change")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> changeGuestOrder(
            @RequestParam Long id,
            @RequestBody OrderService.OrderChangeRequest input,
            HttpSession session) {

        try {

            guestOrder(id, session);

            return ResponseEntity.ok(managementDetails(
                    orderService.changeGuestOrder(id, input)));

        } catch (SecurityException e) {

            return ResponseEntity.status(403)
                    .body(Map.of("message", "Order unavailable."));

        } catch (IllegalArgumentException e) {

            return ResponseEntity.badRequest()
                    .body(Map.of("message", e.getMessage()));

        } catch (IllegalStateException e) {

            return ResponseEntity.status(409)
                    .body(Map.of("message", "Order change requires review."));
        }
    }

    @PostMapping("/owner/api/payments/process-refund")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> processOwnerRefund(
            @RequestParam Long id) {

        try {

            return ResponseEntity.ok(toPaymentDetails(
                    orderService.processOwnerCancellationRefund(id)));

        } catch (IllegalArgumentException e) {

            return ResponseEntity.badRequest()
                    .body(Map.of("message", e.getMessage()));

        } catch (IllegalStateException e) {

            return ResponseEntity.status(409)
                    .body(Map.of("message", "Refund requires review."));
        }
    }

    @PostMapping("/owner/api/payments/refresh-payment")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> refreshOwnerPayment(
            @RequestParam Long id) {

        try {

            return ResponseEntity.ok(toPaymentDetails(
                    orderService.refreshOnlinePayment(id)));

        } catch (IllegalArgumentException e) {

            return ResponseEntity.badRequest()
                    .body(Map.of("message", e.getMessage()));

        } catch (IllegalStateException e) {

            return ResponseEntity.status(409)
                    .body(Map.of("message", "Payment requires verification."));
        }
    }

    @GetMapping("/owner/api/payments/stripe/balance")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> stripeBalance() {

        try {

            return ResponseEntity.ok(
                    paymentService.getStripeBalance());

        } catch (StripeException | IllegalStateException e) {

            return ResponseEntity.status(503)
                    .body(Map.of("message", "Stripe balance is unavailable."));
        }
    }

    @GetMapping("/owner/api/payments/stripe/payouts")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> stripePayouts(
            @RequestParam(required = false) String after) {

        try {

            return ResponseEntity.ok(
                    paymentService.getStripePayouts(after));

        } catch (StripeException | IllegalStateException e) {

            return ResponseEntity.status(503)
                    .body(Map.of("message", "Stripe payouts are unavailable."));
        }
    }

    @GetMapping("/staff/api/payment-status")
    @ResponseBody
    public List<Map<String, Object>> staffPaymentStatus() {

        return orderService.getAllOrders().stream().map(o -> {

            Map<String, Object> m =
                    new java.util.LinkedHashMap<>();

            m.put("orderNumber", o.getOrderNumber());
            m.put("paymentStatus", o.getPaymentStatus());
            m.put("refundStatus", o.getRefundStatus());

            return m;

        }).toList();
    }

    private record ChangeDraft(
            String token,
            OrderService.OrderChangeRequest input,
            List<Object> snapshot,
            BigDecimal total,
            boolean switchToOnline,
            Instant expiresAt) {
    }

    private record CancellationDraft(
            String token,
            String reason,
            String comments,
            List<Object> snapshot,
            BigDecimal refundAmount,
            Instant expiresAt) {
    }

    private Order requireManagedOrder(
            String orderNumber,
            Principal principal,
            HttpSession session) {

        return orderService.getOrderByOrderNumber(orderNumber)
                .filter(order ->
                        canAccessOrder(order, principal, session))
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Order unavailable."));
    }

    @GetMapping("/change-order")
    public String changeOrderPage(
            @RequestParam("orderNumber") String orderNumber,
            Principal principal,
            HttpSession session,
            Model model) {

        Order order = requireManagedOrder(
                orderNumber, principal, session);

        model.addAttribute("order", order);

        boolean eligible =
                orderService.isOrderChangeEligible(order);

        model.addAttribute("eligible", eligible);

        if (!eligible) {

            model.addAttribute(
                    "errorMessage",
                    "This order is no longer eligible for changes.");
        }

        return "change-order";
    }

    private void requireUnchanged(
            Map<String, String> fields,
            String field,
            String originalValue) {

        if (!fields.containsKey(field)) {

            return;
        }

        String submitted = fields.get(field);

        String original = originalValue == null
                ? "" : originalValue.trim();

        submitted = submitted == null
                ? "" : submitted.trim();

        if (!original.equalsIgnoreCase(submitted)) {

            throw new IllegalArgumentException(
                    "Changing " + field
                    + " requires separate order review.");
        }
    }

    @PostMapping("/review-order-changes")
    public String reviewOrderChanges(
            @RequestParam("orderNumber") String orderNumber,
            @RequestParam Map<String, String> fields,
            Principal principal,
            HttpSession session,
            Model model) {

        Order order = requireManagedOrder(
                orderNumber, principal, session);

        session.removeAttribute(
                "changeDraft." + order.getId());

        try {

            requireUnchanged(
                    fields, "orderMethod", order.getOrderMethod());

            requireUnchanged(
                    fields, "deliveryStreet", order.getDeliveryStreet());

            requireUnchanged(
                    fields, "deliveryUnit", order.getDeliveryUnit());

            requireUnchanged(
                    fields, "deliveryCity", order.getDeliveryCity());

            requireUnchanged(
                    fields, "deliveryProvince", order.getDeliveryProvince());

            requireUnchanged(
                    fields, "deliveryPostalCode",
                    order.getDeliveryPostalCode());

            String selectedPayment = fields.get("paymentMethod");

            boolean switchToOnline =
                    "ONLINE_CARD".equalsIgnoreCase(selectedPayment)
                    && "Pay at Pickup".equalsIgnoreCase(order.getPaymentMethod());

            if (switchToOnline) {

                orderService.validatePickupPaymentSwitch(order);

            } else if (selectedPayment != null
                    && !selectedPayment.replace('_', ' ')
                            .equalsIgnoreCase(order.getPaymentMethod())) {

                throw new IllegalArgumentException(
                        "Changing this payment method is not supported.");
            }

            OrderService.OrderChangeRequest input =
                    new OrderService.OrderChangeRequest(
                            fields.get("icingColor"),
                            fields.get("cookieMessage"),
                            LocalDate.parse(fields.get("requiredDate")),
                            fields.get("requiredTime"),
                            fields.get("firstName"),
                            fields.get("lastName"),
                            fields.get("phone"),
                            fields.get("email"),
                            Integer.valueOf(fields.get("quantity")),
                            "true".equalsIgnoreCase(fields.get("giftOrder")),
                            fields.get("recipientName"),
                            fields.get("recipientPhone"),
                            fields.get("giftMessage"),
                            fields.get("giftInstructions"));

            Order preview = orderService.previewOrderChange(
                    order, input);

            String token = UUID.randomUUID().toString();

            ChangeDraft draft = new ChangeDraft(
                    token,
                    input,
                    orderService.orderSnapshot(order),
                    preview.getTotalAmount(),
                    switchToOnline,
                    Instant.now().plusSeconds(1800));
            session.setAttribute(
                    "changeDraft." + order.getId(), draft);

            model.addAttribute("order", order);
            model.addAttribute("updatedOrder", preview);
            model.addAttribute("reviewToken", token);
            model.addAttribute("confirmationEnabled", true);

            return "review-order-changes";

        } catch (DateTimeParseException ex) {

            model.addAttribute(
                    "errorMessage",
                    "Please select a valid date.");

        } catch (IllegalArgumentException ex) {

            model.addAttribute(
                    "errorMessage", ex.getMessage());

        } catch (IllegalStateException ex) {

            model.addAttribute(
                    "errorMessage",
                    "Order changes could not be verified.");
        }

        model.addAttribute("order", order);

        model.addAttribute(
                "eligible",
                orderService.isOrderChangeEligible(order));

        return "change-order";
    }

    @PostMapping("/confirm-order-changes")
    public String confirmOrderChanges(
            @RequestParam("orderNumber") String orderNumber,
            @RequestParam(name = "reviewToken",
                          required = false) String reviewToken,
            Principal principal,
            HttpSession session,
            RedirectAttributes redirect) {

        Order order = requireManagedOrder(
                orderNumber, principal, session);

        String key = "changeDraft." + order.getId();

        ChangeDraft draft =
                (ChangeDraft) session.getAttribute(key);

        if (draft == null
                || Instant.now().isAfter(draft.expiresAt())
                || !Objects.equals(draft.token(), reviewToken)) {

            redirect.addAttribute("orderNumber", orderNumber);

            redirect.addFlashAttribute(
                    "errorMessage",
                    "Your review has expired. Please review again.");

            return "redirect:/change-order";
        }

        try {

            OrderService.ReviewedChangeResult result =
                    orderService.confirmReviewedChange(
                            order.getId(),
                            draft.input(),
                            draft.snapshot(),
                            draft.total(),
                            order.getCustomer() == null,
                            draft.switchToOnline(),
                            draft.token());

            session.removeAttribute(key);

            if (result.checkoutUrl() != null) {
                return "redirect:" + result.checkoutUrl();
            }

            redirect.addAttribute("orderNumber", orderNumber);

            redirect.addFlashAttribute(
                    "successMessage",
                    "Order changes saved successfully.");

            return "redirect:/order-confirmation";

        } catch (IllegalArgumentException | IllegalStateException ex) {

            session.removeAttribute(key);

            redirect.addAttribute("orderNumber", orderNumber);

            redirect.addFlashAttribute(
                    "errorMessage",
                    "Changes could not be saved. Please review "
                    + "your order and availability again.");

            return "redirect:/change-order";
        }
    }
    @GetMapping("/cancellation-reason")
    public String cancellationReasonPage(
            @RequestParam("orderNumber") String orderNumber,
            Principal principal,
            HttpSession session,
            Model model) {

        Order order = requireManagedOrder(
                orderNumber, principal, session);

        model.addAttribute("order", order);

        model.addAttribute(
                "eligible",
                orderService.isOrderChangeEligible(order));

        return "cancellation-reason";
    }

    private String refundMethod(
            Order order,
            BigDecimal amount) {

        if (amount == null) {

            return null;
        }

        if (amount.signum() == 0) {

            return "No refund required";
        }

        return order.getPaymentMethod();
    }

    @PostMapping("/refund-details")
    public String prepareRefundDetails(
            @RequestParam("orderNumber") String orderNumber,
            @RequestParam("cancellationReason") String reason,
            @RequestParam(
                    name = "cancellationComments",
                    required = false) String comments,
            Principal principal,
            HttpSession session,
            RedirectAttributes redirect) {

        Order order = requireManagedOrder(
                orderNumber, principal, session);

        String key = "cancelDraft." + order.getId();

        session.removeAttribute(key);

        redirect.addAttribute("orderNumber", orderNumber);

        try {

            BigDecimal amount =
                    orderService.previewCancellation(
                            order, reason, comments);

            CancellationDraft draft = new CancellationDraft(
                    UUID.randomUUID().toString(),
                    reason,
                    comments,
                    orderService.orderSnapshot(order),
                    amount,
                    Instant.now().plusSeconds(1800));

            session.setAttribute(key, draft);

            return "redirect:/refund-details";

        } catch (IllegalArgumentException | IllegalStateException ex) {

            redirect.addFlashAttribute(
                    "errorMessage",
                    "Cancellation or refund information "
                    + "could not be verified.");

            return "redirect:/cancellation-reason";
        }
    }

    private CancellationDraft getCancellationDraft(
            Order order,
            HttpSession session) {

        CancellationDraft draft =
                (CancellationDraft) session.getAttribute(
                        "cancelDraft." + order.getId());

        if (draft == null
                || Instant.now().isAfter(draft.expiresAt())
                || !orderService.orderSnapshot(order)
                        .equals(draft.snapshot())) {

            return null;
        }

        return draft;
    }

    private void addCancellationReview(
            Model model,
            Order order,
            CancellationDraft draft) {

        model.addAttribute("order", order);
        model.addAttribute("reviewToken", draft.token());
        model.addAttribute("cancellationReason", draft.reason());
        model.addAttribute("cancellationComments", draft.comments());
        model.addAttribute("refundAmount", draft.refundAmount());

        model.addAttribute(
                "refundMethod",
                refundMethod(order, draft.refundAmount()));
    }

    @GetMapping("/refund-details")
    public String refundDetailsPage(
            @RequestParam("orderNumber") String orderNumber,
            Principal principal,
            HttpSession session,
            Model model,
            RedirectAttributes redirect) {

        Order order = requireManagedOrder(
                orderNumber, principal, session);

        CancellationDraft draft =
                getCancellationDraft(order, session);

        if (draft == null) {

            redirect.addAttribute("orderNumber", orderNumber);

            redirect.addFlashAttribute(
                    "errorMessage",
                    "Please review cancellation again.");

            return "redirect:/cancellation-reason";
        }

        addCancellationReview(model, order, draft);

        return "refund-details";
    }

    @PostMapping("/review-cancellation")
    public String reviewCancellation(
            @RequestParam("orderNumber") String orderNumber,
            @RequestParam(
                    name = "reviewToken",
                    required = false) String reviewToken,
            Principal principal,
            HttpSession session,
            Model model,
            RedirectAttributes redirect) {

        Order order = requireManagedOrder(
                orderNumber, principal, session);

        CancellationDraft draft =
                getCancellationDraft(order, session);

        if (draft == null
                || !Objects.equals(draft.token(), reviewToken)) {

            redirect.addAttribute("orderNumber", orderNumber);

            redirect.addFlashAttribute(
                    "errorMessage",
                    "Please review cancellation again.");

            return "redirect:/cancellation-reason";
        }

        addCancellationReview(model, order, draft);

        return "confirm-cancellation";
    }

    @PostMapping("/confirm-cancellation")
    public String confirmCancellation(
            @RequestParam("orderNumber") String orderNumber,
            @RequestParam(
                    name = "reviewToken",
                    required = false) String reviewToken,
            Principal principal,
            HttpSession session,
            RedirectAttributes redirect) {

        Order order = requireManagedOrder(
                orderNumber, principal, session);

        redirect.addAttribute("orderNumber", orderNumber);

        String key = "cancelDraft." + order.getId();

        CancellationDraft draft =
                getCancellationDraft(order, session);

        if (draft == null
                || !Objects.equals(draft.token(), reviewToken)) {

            redirect.addFlashAttribute(
                    "errorMessage",
                    "Please review cancellation again.");

            return "redirect:/cancellation-reason";
        }

        boolean guest = order.getCustomer() == null;

        Order cancelled;

        try {

            cancelled = orderService.confirmReviewedCancellation(
                    order.getId(),
                    draft.reason(),
                    draft.comments(),
                    draft.snapshot(),
                    draft.refundAmount(),
                    guest);

        } catch (IllegalArgumentException | IllegalStateException ex) {

            session.removeAttribute(key);

            redirect.addFlashAttribute(
                    "errorMessage",
                    "Cancellation could not be completed. "
                    + "Please review the order again.");

            return "redirect:/cancellation-reason";
        }

        session.removeAttribute(key);

        if (cancelled.getRefundAmount() != null
                && cancelled.getRefundAmount().signum() > 0) {

            try {

                if (guest) {

                    orderService.processGuestCancellationRefund(
                            cancelled.getId());

                } else {

                    orderService.processCustomerCancellationRefund(
                            cancelled.getId());
                }

            } catch (IllegalArgumentException | IllegalStateException ex) {

                redirect.addFlashAttribute(
                        "errorMessage",
                        "The order is cancelled, but the refund "
                        + "requires further review.");
            }
        }

        return "redirect:/cancellation-confirmation";
    }

    @GetMapping("/cancellation-confirmation")
    public String cancellationConfirmationPage(
            @RequestParam("orderNumber") String orderNumber,
            Principal principal,
            HttpSession session,
            Model model) {

        Order order = requireManagedOrder(
                orderNumber, principal, session);

        model.addAttribute("order", order);

        model.addAttribute(
                "cancellationReason", order.getCancellationReason());

        model.addAttribute(
                "cancellationComments", order.getCancellationComments());

        model.addAttribute(
                "refundAmount", order.getRefundAmount());

        model.addAttribute(
                "refundStatus", order.getRefundStatus());

        model.addAttribute(
                "refundMethod",
                refundMethod(order, order.getRefundAmount()));

        return "cancellation-confirmation";
    }

    @GetMapping("/owner/api/payments/stripe/account")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> stripeAccount() {

        try {

            return ResponseEntity.ok(
                    paymentService.getStripeAccountInfo());

        } catch (StripeException | IllegalStateException ex) {

            return ResponseEntity.status(503).body(
                    Map.of(
                        "connected", false,
                        "message", "Stripe verification unavailable."));
        }
    }

    @GetMapping({
        "/owner/api/payments/methods",
        "/payment/methods"
    })
    @ResponseBody
    public Map<String, Object> acceptedPaymentMethods() {

        return paymentService.getAcceptedPaymentMethods();
    }

    public record PaymentMethodsRequest(
            Boolean onlineCardEnabled,
            Boolean payAtPickupEnabled) {
    }

    @PutMapping("/owner/api/payments/methods")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> updatePaymentMethods(
            @RequestBody PaymentMethodsRequest request) {

        try {

            businessSettingsService.updatePaymentMethods(
                    request.onlineCardEnabled(),
                    request.payAtPickupEnabled());

            return ResponseEntity.ok(
                    paymentService.getAcceptedPaymentMethods());

        } catch (IllegalArgumentException ex) {

            return ResponseEntity.badRequest().body(
                    Map.of("message", ex.getMessage()));
        }
    }

    @GetMapping("/owner/api/payments/details/verified")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> verifiedPaymentDetails(
            @RequestParam Long id) {

        try {

            Order order = orderService.getOrderById(id)
                    .orElseThrow(() ->
                        new IllegalArgumentException(
                            "Order not found."));

            return ResponseEntity.ok(
                    paymentService.getVerifiedPaymentDetails(order));

        } catch (IllegalArgumentException ex) {

            return ResponseEntity.badRequest().body(
                    Map.of("message", ex.getMessage()));

        } catch (StripeException | IllegalStateException ex) {

            return ResponseEntity.status(503).body(
                    Map.of("message",
                        "Verified payment information unavailable."));
        }
    }

    @PostMapping("/owner/api/payments/refund")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> additionalRefund(
            @RequestParam Long id,
            @RequestBody OrderService.OwnerRefundRequest input) {

        try {

            return ResponseEntity.ok(
                    orderService.processAdditionalRefund(id, input));

        } catch (IllegalArgumentException ex) {

            return ResponseEntity.badRequest().body(
                    Map.of("message", ex.getMessage()));

        } catch (IllegalStateException ex) {

            return ResponseEntity.status(409).body(
                    Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/owner/api/payments/refund-history/refresh")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> refreshAdditionalRefund(
            @RequestParam Long id) {

        try {

            return ResponseEntity.ok(
                    orderService.refreshAdditionalRefund(id));

        } catch (IllegalArgumentException ex) {

            return ResponseEntity.badRequest().body(
                    Map.of("message", ex.getMessage()));

        } catch (IllegalStateException ex) {

            return ResponseEntity.status(409).body(
                    Map.of("message", ex.getMessage()));
        }
    }
}