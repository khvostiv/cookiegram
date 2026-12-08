package com.cookiegram.service;

import com.cookiegram.TestFixtures;
import com.cookiegram.model.Order;
import com.stripe.model.checkout.Session;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:paymentverification;DB_CLOSE_DELAY=-1")
@Transactional
class PaymentVerificationTests {
    @Autowired private OrderService orders;
    @MockitoSpyBean private PaymentService payment;

    private Order onlineOrder() {
        Order o = new Order();
        o.setQuantity(1);
        o.setIcingColor("Blue");
        o.setCookieMessage("Payment test");
        o.setOrderMethod("Pickup");
        o.setRequiredDate(TestFixtures.futureDate());
        o.setRequiredTime("12:00");
        o.setFirstName("Test");
        o.setLastName("Customer");
        o.setEmail("test@cookiegram.test");
        o.setPhone("4165551234");
        Order saved = orders.createCheckoutOrder(o, "ONLINE_CARD", UUID.randomUUID().toString());
        return orders.saveStripeSession(saved.getId(), "cs_test_" + UUID.randomUUID());
    }

    private Session verifiedSession(Order o, String status) {
        Session s = new Session();
        s.setId(o.getStripeSessionId());
        s.setCurrency("cad");
        s.setPaymentStatus(status);
        s.setStatus("complete");
        s.setAmountTotal(o.getTotalAmount().movePointRight(2).longValueExact());
        s.setMetadata(Map.of("orderId", o.getId().toString()));
        return s;
    }

    @Test
    void verifiedPaidSessionUpdatesOrderOnlyOnce() throws Exception {
        Order order = onlineOrder();
        doReturn(verifiedSession(order, "paid")).when(payment).retrieveSession(order.getStripeSessionId());
        Order paid = orders.markPaymentPaid(order.getStripeSessionId()).orElseThrow();
        assertEquals("Paid", paid.getPaymentStatus());
        assertEquals("Order Placed", paid.getStatus());
        var recordedAt = paid.getPaymentRecordedAt();
        assertNotNull(recordedAt);
        assertEquals(recordedAt, orders.markPaymentPaid(order.getStripeSessionId()).orElseThrow().getPaymentRecordedAt());
    }

    @Test
    void unpaidProviderResponseDoesNotMarkOrderPaid() throws Exception {
        Order order = onlineOrder();
        doReturn(verifiedSession(order, "unpaid")).when(payment).retrieveSession(order.getStripeSessionId());
        assertThrows(IllegalStateException.class, () -> orders.markPaymentPaid(order.getStripeSessionId()));
        assertEquals("Payment Pending", order.getPaymentStatus());
    }

    @Test
    void mismatchedStripeAmountIsRejected() throws Exception {
        Order order = onlineOrder();
        Session session = verifiedSession(order, "paid");
        session.setAmountTotal(1L);
        doReturn(session).when(payment).retrieveSession(order.getStripeSessionId());
        assertThrows(IllegalStateException.class, () -> orders.markPaymentPaid(order.getStripeSessionId()));
        assertEquals("Payment Pending", order.getPaymentStatus());
    }

    @Test
    void sessionForDifferentOrderIsRejected() throws Exception {
        Order order = onlineOrder();
        Session session = verifiedSession(order, "paid");
        session.setMetadata(Map.of("orderId", "-1"));
        doReturn(session).when(payment).retrieveSession(order.getStripeSessionId());
        assertThrows(IllegalStateException.class, () -> orders.markPaymentPaid(order.getStripeSessionId()));
        assertEquals("Payment Pending", order.getPaymentStatus());
    }
}
