package com.cookiegram.service;

import com.cookiegram.TestFixtures;
import com.cookiegram.model.*;
import com.cookiegram.repository.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:businessregression;DB_CLOSE_DELAY=-1")
@Transactional
class OrderRegressionTests {
    @Autowired private OrderService orders;
    @Autowired private OrderRepository repository;
    @Autowired private ProductRepository products;
    @Autowired private CustomerRepository customers;
    @Autowired private PasswordEncoder encoder;
    @Autowired private PaymentService payment;
    @Autowired private BusinessSettingsService business;

    private Order draft() {
        Order o = new Order();
        o.setProductId(products.findByNameIgnoreCase("Chocolate Chip Cookie Pizza").orElseThrow().getId());
        o.setQuantity(1);
        o.setIcingColor("Blue");
        o.setCookieMessage("Happy Birthday!");
        o.setOccasion("Birthday");
        o.setOrderMethod("Pickup");
        o.setRequiredDate(TestFixtures.futureDate());
        o.setRequiredTime("12:00");
        o.setFirstName("Test");
        o.setLastName("Customer");
        o.setEmail("guest@cookiegram.test");
        o.setPhone("4165551234");
        return o;
    }

    private Order checkout(Order o) {
        return orders.createCheckoutOrder(o, "PAY_AT_PICKUP", UUID.randomUUID().toString());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 12})
    void acceptsQuantityBoundaries(int quantity) {
        Order o = draft();
        o.setQuantity(quantity);
        Order saved = checkout(o);
        assertEquals(quantity, saved.getQuantity());
        assertEquals(0, saved.getUnitPrice().multiply(BigDecimal.valueOf(quantity)).compareTo(saved.getSubtotal()));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 13})
    void rejectsInvalidQuantityWithoutSaving(int quantity) {
        Order o = draft();
        o.setQuantity(quantity);
        long before = repository.count();
        assertThrows(IllegalArgumentException.class, () -> checkout(o));
        assertEquals(before, repository.count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"White", "Red", "Blue", "Pink", "Yellow", "Green"})
    void acceptsAllSupportedIcingColours(String colour) {
        Order o = draft();
        o.setIcingColor(colour);
        o.setCookieMessage("x".repeat(40));
        assertEquals(colour, checkout(o).getIcingColor());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"})
    void rejectsInvalidCookieMessage(String message) {
        Order o = draft();
        o.setCookieMessage(message);
        assertThrows(IllegalArgumentException.class, () -> checkout(o));
    }

    @Test
    void rejectsUnknownIcingColour() {
        Order o = draft();
        o.setIcingColor("Purple");
        assertThrows(IllegalArgumentException.class, () -> checkout(o));
    }

    @Test
    void rejectsPastSchedule() {
        Order o = draft();
        o.setRequiredDate(LocalDate.now(ZoneId.of("America/Toronto")).minusDays(1));
        assertThrows(IllegalArgumentException.class, () -> checkout(o));
    }

    @Test
    void rejectsInvalidCustomerEmail() {
        Order o = draft();
        o.setEmail("not-an-email");
        assertThrows(IllegalArgumentException.class, () -> checkout(o));
    }

    @Test
    void rejectsUnavailableProductEvenWhenFrontendIsBypassed() {
        Order o = draft();
        Product p = products.findById(o.getProductId()).orElseThrow();
        p.setAvailable(false);
        products.saveAndFlush(p);
        assertThrows(IllegalArgumentException.class, () -> checkout(o));
    }

    @Test
    void currentDatabasePriceOverridesSubmittedPrice() {
        Order o = draft();
        Product p = products.findById(o.getProductId()).orElseThrow();
        p.setPrice(new BigDecimal("31.25"));
        products.saveAndFlush(p);
        o.setUnitPrice(new BigDecimal("0.01"));
        o.setTotalAmount(new BigDecimal("0.01"));
        o.setQuantity(2);
        Order saved = checkout(o);
        assertEquals(new BigDecimal("31.25"), saved.getUnitPrice());
        assertEquals(new BigDecimal("62.50"), saved.getSubtotal());
        assertEquals(new BigDecimal("70.63"), saved.getTotalAmount());
    }

    @Test
    void giftPickupKeepsPurchaserAndRecipientSeparate() {
        Order o = draft();
        o.setGiftOrder(true);
        o.setRecipientName("Gift Recipient");
        o.setGiftMessage("Separate gift note");
        Order saved = checkout(o);
        assertEquals("Test", saved.getFirstName());
        assertEquals("Gift Recipient", saved.getRecipientName());
        assertEquals("Separate gift note", saved.getGiftMessage());
        assertEquals("Happy Birthday!", saved.getCookieMessage());
        assertEquals(0, BigDecimal.ZERO.compareTo(saved.getDeliveryFee()));
    }

    @Test
    void giftRequiresRecipientName() {
        Order o = draft();
        o.setGiftOrder(true);
        assertThrows(IllegalArgumentException.class, () -> checkout(o));
    }

    @Test
    void ownerCanFindAndUpdateOrderWithHistory() {
        Order o = checkout(draft());
        assertTrue(orders.getFilteredOrders("Order Placed", "Pickup", o.getRequiredDate(),
                o.getOrderNumber()).stream().anyMatch(x -> x.getId().equals(o.getId())));
        assertEquals("Preparing", orders.updateOrderStatus(o.getId(), "Preparing").getStatus());
        assertTrue(orders.getOrderStatusHistory(o.getId()).stream()
                .anyMatch(x -> "Preparing".equals(x.getNewStatus())));
        assertThrows(IllegalArgumentException.class, () -> orders.updateOrderStatus(o.getId(), "Invalid status"));
    }

    @Test
    void orderSearchForUnknownNumberReturnsNoResults() {
        assertTrue(orders.getFilteredOrders("", "", null, "missing-" + UUID.randomUUID()).isEmpty());
    }

    @Test
    void cancellationAndChangeDeadlineUsesTorontoTime() {
        Order o = draft();
        o.setStatus("Order Placed");
        ZonedDateTime now = ZonedDateTime.now(ZoneId.of("America/Toronto"));
        ZonedDateTime soon = now.plusHours(12);
        o.setRequiredDate(soon.toLocalDate());
        o.setRequiredTime(soon.toLocalTime().withSecond(0).withNano(0).toString());
        assertFalse(orders.isOrderChangeEligible(o));
        o.setRequiredDate(now.plusDays(3).toLocalDate());
        o.setRequiredTime("12:00");
        assertTrue(orders.isOrderChangeEligible(o));
        o.setStatus("Preparing");
        assertFalse(orders.isOrderChangeEligible(o));
    }

    @Test
    void eligibleGuestOrderCanBeChangedAndRepriced() {
        Order o = checkout(draft());
        var input = new OrderService.OrderChangeRequest("Pink", "Updated message", null,
                null, null, null, null, null, 2, null, null, null, null, null);
        Order preview = orders.previewOrderChange(o, input);
        assertEquals(1, o.getQuantity());
        assertEquals(2, preview.getQuantity());
        Order changed = orders.changeGuestOrder(o.getId(), input);
        assertEquals(o.getId(), changed.getId());
        assertEquals(2, changed.getQuantity());
        assertEquals("Pink", changed.getIcingColor());
        assertEquals("Updated message", changed.getCookieMessage());
        assertEquals(new BigDecimal("49.98"), changed.getSubtotal());
    }

    @Test
    void unpaidPickupCancellationPersistsReasonAndPreventsDuplicate() {
        Order o = checkout(draft());
        Order cancelled = orders.cancelGuestOrder(o.getId(), "Change in plans", "Test cancellation");
        assertEquals("Cancelled", cancelled.getStatus());
        assertEquals("Payment Cancelled", cancelled.getPaymentStatus());
        assertEquals("Change in plans", cancelled.getCancellationReason());
        assertEquals(0, BigDecimal.ZERO.compareTo(cancelled.getRefundAmount()));
        assertThrows(IllegalArgumentException.class,
                () -> orders.cancelGuestOrder(o.getId(), "Change in plans", ""));
    }

    @Test
    void preparingOrderCannotBeCancelled() {
        Order o = checkout(draft());
        orders.updateOrderStatus(o.getId(), "Preparing");
        assertThrows(IllegalArgumentException.class,
                () -> orders.cancelGuestOrder(o.getId(), "Change in plans", ""));
    }

    @Test
    void pickupPaymentRequiresExactAmount() {
        Order o = checkout(draft());
        assertThrows(IllegalArgumentException.class, () -> orders.recordPickupPayment(o.getId(), new BigDecimal("0.01")));
        assertEquals("Payment Pending", o.getPaymentStatus());
    }

    @Test
    void pickupPaymentRecordsPaidOnlyOnce() {
        Order o = checkout(draft());
        Order paid = orders.recordPickupPayment(o.getId(), o.getTotalAmount());
        assertEquals("Paid", paid.getPaymentStatus());
        assertNotNull(paid.getPaymentRecordedAt());
        var timestamp = paid.getPaymentRecordedAt();
        assertEquals(timestamp, orders.recordPickupPayment(o.getId(), o.getTotalAmount()).getPaymentRecordedAt());
    }

    @Test
    void reorderUsesStableProductIdAndDoesNotOverwriteOriginal() {
        Customer c = TestFixtures.customer(customers, encoder);
        Order o = draft();
        o.setCustomer(c);
        o.setEmail(c.getEmail());
        Order original = checkout(o);
        Product p = products.findById(original.getProductId()).orElseThrow();
        p.setName("Renamed cookie");
        p.setPrice(new BigDecimal("29.00"));
        products.saveAndFlush(p);
        Order copy = orders.prepareReorder(original.getId(), c.getEmail()).orElseThrow();
        assertNull(copy.getId());
        assertNull(copy.getRequiredDate());
        assertEquals(p.getId(), copy.getProductId());
        assertEquals("Renamed cookie", copy.getProductName());
        assertEquals("Birthday", copy.getOccasion());
        copy.setRequiredDate(TestFixtures.futureDate());
        copy.setRequiredTime("12:00");
        copy.setOrderMethod("Pickup");
        copy.setFirstName("Test");
        copy.setLastName("Customer");
        copy.setEmail(c.getEmail());
        copy.setPhone("4165551234");
        Order next = checkout(copy);
        assertNotEquals(original.getOrderNumber(), next.getOrderNumber());
        assertEquals(new BigDecimal("29.00"), next.getUnitPrice());
        assertEquals(new BigDecimal("24.99"), original.getUnitPrice());
        assertEquals("Chocolate Chip Cookie Pizza", original.getProductName());
        assertEquals(2, orders.getOrdersForCustomer(c.getEmail()).size());
    }

    @Test
    void customerCannotReadOrReorderAnotherCustomersOrder() {
        Customer c = TestFixtures.customer(customers, encoder);
        Customer other = TestFixtures.customer(customers, encoder);
        Order o = draft();
        o.setCustomer(c);
        Order saved = checkout(o);
        assertTrue(orders.getCustomerOrderById(saved.getId(), other.getEmail()).isEmpty());
        assertTrue(orders.prepareReorder(saved.getId(), other.getEmail()).isEmpty());
        assertTrue(orders.getOrdersForCustomer(other.getEmail()).isEmpty());
    }

    @Test
    void unavailableProductCannotBeReordered() {
        Customer c = TestFixtures.customer(customers, encoder);
        Order o = draft();
        o.setCustomer(c);
        Order saved = checkout(o);
        Product p = products.findById(saved.getProductId()).orElseThrow();
        p.setAvailable(false);
        products.saveAndFlush(p);
        assertTrue(orders.prepareReorder(saved.getId(), c.getEmail()).isEmpty());
    }
}
