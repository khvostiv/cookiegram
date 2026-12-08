package com.cookiegram.service;

import com.cookiegram.TestFixtures;
import com.cookiegram.model.Order;
import com.cookiegram.repository.BulkOrderRequestRepository;
import com.cookiegram.repository.BusinessSettingsRepository;
import com.cookiegram.repository.CustomerRepository;
import com.cookiegram.repository.ProductRepository;
import com.stripe.model.checkout.Session;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:bulkpayment;DB_CLOSE_DELAY=-1")
@Transactional
class BulkPaymentTests {
    @Autowired private BulkOrderService bulk;
    @Autowired private OrderService orders;
    @Autowired private BulkOrderRequestRepository requests;
    @Autowired private BusinessSettingsRepository settings;
    @Autowired private CustomerRepository customers;
    @Autowired private ProductRepository products;
    @Autowired private PasswordEncoder encoder;
    @MockitoSpyBean private PaymentService payment;

    private Long productId() {
        return products.findByNameIgnoreCase("Chocolate Chip Cookie Pizza").orElseThrow().getId();
    }

    private BulkOrderService.BulkInput pickup() {
        return new BulkOrderService.BulkInput(productId(), 13, "Birthday", "Blue icing",
                TestFixtures.futureDate(), "12:00", "Pickup");
    }

    private BulkOrderService.ConfirmInput onlineApproval() {
        return new BulkOrderService.ConfirmInput("Blue", "Happy birthday", "4165551234",
                "Approved for preparation", "ONLINE_CARD");
    }

    private Session openSession(Order order) {
        Session session = new Session();
        session.setId("cs_test_bulk_" + order.getId());
        session.setStatus("open");
        session.setPaymentStatus("unpaid");
        session.setCurrency("cad");
        session.setAmountTotal(order.getTotalAmount().movePointRight(2).longValueExact());
        session.setMetadata(Map.of("orderId", order.getId().toString()));
        session.setUrl("https://checkout.stripe.test/" + order.getId());
        return session;
    }

    @Test
    void registeredBulkApprovalCreatesOneOrderAndVerifiedPaymentConfirmsIt() throws Exception {
        var customer = TestFixtures.customer(customers, encoder);
        var request = bulk.submit(customer.getEmail(), pickup());
        assertTrue(bulk.availability(request.getId()).scheduleAvailable());
        var approved = bulk.confirmPickup(request.getId(), onlineApproval());
        assertEquals("Approved", approved.getStatus());
        assertEquals(approved.getLinkedOrderId(), bulk.confirmPickup(request.getId(), onlineApproval()).getLinkedOrderId());
        Order order = orders.getOrderById(approved.getLinkedOrderId()).orElseThrow();
        var view = bulk.customerView(approved);
        assertTrue(view.canPay());
        assertEquals("Payment Pending", view.paymentStatus());
        assertEquals(order.getTotalAmount(), view.totalAmount());
        Session session = openSession(order);
        doReturn(session).when(payment).createCheckoutSession(any(Order.class), anyString(), any(Instant.class));
        doReturn(session).when(payment).retrieveSession(session.getId());
        assertEquals(session.getUrl(), bulk.startCustomerPayment(request.getId(), customer.getEmail()).checkoutUrl());
        assertEquals(session.getUrl(), bulk.startCustomerPayment(request.getId(), customer.getEmail()).checkoutUrl());
        verify(payment, times(1)).createCheckoutSession(any(Order.class), anyString(), any(Instant.class));
        session.setPaymentStatus("paid");
        session.setStatus("complete");
        orders.markPaymentPaid(session.getId()).orElseThrow();
        assertEquals("Paid", bulk.customerView(approved).paymentStatus());
        assertEquals("Confirmed", bulk.customerView(approved).status());
        assertFalse(bulk.customerView(approved).canPay());
    }

    @Test
    void guestDeliveryUsesConfiguredPricingAndPrivateCode() throws Exception {
        var config = settings.findAll().get(0);
        config.setDeliveryFee(new BigDecimal("17.50"));
        config.setHstRate(new BigDecimal("0.12"));
        settings.saveAndFlush(config);
        var guest = bulk.submitGuest(new BulkOrderService.GuestBulkInput(productId(), 13,
                "Wedding", "Congratulations", TestFixtures.futureDate(), "12:00", "GTA Delivery",
                "Guest", "Test", "bulk@cookiegram.test", "4165551234", "4165551234",
                "100 Main Street", "", "Toronto", "Ontario", "M5V 2T6", "Call on arrival"));
        var request = bulk.confirmPickup(guest.request().id(), onlineApproval());
        Order order = orders.getOrderById(request.getLinkedOrderId()).orElseThrow();
        assertEquals(0, order.getDeliveryFee().compareTo(new BigDecimal("17.50")));
        assertEquals("Call on arrival", order.getDeliveryInstructions());
        assertEquals(0, order.getHstAmount().compareTo(order.getSubtotal().add(order.getDeliveryFee())
                .multiply(new BigDecimal("0.12")).setScale(2, java.math.RoundingMode.HALF_UP)));
        assertEquals("Approved", bulk.trackGuest(guest.trackingToken()).status());
        Session session = openSession(order);
        doReturn(session).when(payment).createCheckoutSession(any(Order.class), anyString(), any(Instant.class));
        assertEquals(session.getUrl(), bulk.startGuestPayment(request.getId(), guest.trackingToken()).checkoutUrl());
        doReturn(session).when(payment).retrieveSession(session.getId());
        session.setPaymentStatus("paid");
        session.setStatus("complete");
        orders.markPaymentPaid(session.getId()).orElseThrow();
        assertEquals("Confirmed", bulk.trackGuest(guest.trackingToken()).status());
    }

    @Test
    void wrongCustomerCannotStartPayment() {
        var owner = TestFixtures.customer(customers, encoder);
        var other = TestFixtures.customer(customers, encoder);
        var request = bulk.submit(owner.getEmail(), pickup());
        assertThrows(SecurityException.class, () -> bulk.startCustomerPayment(request.getId(), other.getEmail()));
    }

    @Test
    void guestCodeCannotPayForAnotherRequest() {
        var guest = bulk.submitGuest(new BulkOrderService.GuestBulkInput(productId(), 13,
                "Birthday", "Test", TestFixtures.futureDate(), "12:00", "Pickup",
                "Guest", "Test", "guest@cookiegram.test", "4165551234"));
        assertThrows(SecurityException.class, () ->
                bulk.startGuestPayment(guest.request().id() + 1, guest.trackingToken()));
    }

    @Test
    void pickupCanStillBeApprovedWithPaymentAtPickup() {
        var customer = TestFixtures.customer(customers, encoder);
        var request = bulk.submit(customer.getEmail(), pickup());
        var approved = bulk.confirmPickup(request.getId(), new BulkOrderService.ConfirmInput(
                "Blue", "Happy birthday", "4165551234", "Approved", "PAY_AT_PICKUP"));
        var view = bulk.customerView(approved);
        assertEquals("Confirmed", view.status());
        assertEquals("Pay at Pickup", view.paymentMethod());
        assertEquals("Order Placed", view.orderStatus());
        assertFalse(view.canPay());
    }

    @Test
    void ownerCannotApproveAnUnavailableDate() {
        var customer = TestFixtures.customer(customers, encoder);
        var request = bulk.submit(customer.getEmail(), pickup());
        request.setRequiredDate(TestFixtures.futureDate().minusDays(5));
        requests.saveAndFlush(request);
        assertFalse(bulk.availability(request.getId()).scheduleAvailable());
        assertThrows(IllegalArgumentException.class, () -> bulk.confirmPickup(request.getId(), onlineApproval()));
    }

    @Test
    void unstartedExpiredApprovalCancelsTheOrder() {
        var customer = TestFixtures.customer(customers, encoder);
        var approved = bulk.confirmPickup(bulk.submit(customer.getEmail(), pickup()).getId(), onlineApproval());
        approved.setPaymentDeadline(Instant.now().minusSeconds(60));
        requests.saveAndFlush(approved);
        bulk.expireUnstartedPayments();
        assertEquals("Cancelled", bulk.customerView(approved).status());
        assertEquals("Payment Cancelled", bulk.customerView(approved).paymentStatus());
        assertFalse(bulk.customerView(approved).canPay());
    }
}
