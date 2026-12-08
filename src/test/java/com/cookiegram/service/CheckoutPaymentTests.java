package com.cookiegram.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import com.cookiegram.TestFixtures;
import com.stripe.model.checkout.Session;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.mockito.Mockito.doReturn;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import com.cookiegram.model.Order;
import com.cookiegram.repository.OrderRepository;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:checkouttestdb;DB_CLOSE_DELAY=-1",
		"spring.jpa.hibernate.ddl-auto=create-drop"
})
@Transactional
class CheckoutPaymentTests {

	@Autowired
	private OrderService orderService;

	@Autowired
	private OrderRepository orderRepository;
    @MockitoSpyBean private PaymentService paymentService;

	// Pickup order should allow Pay at Pickup and calculate totals correctly.
	@Test
	void pickupOrderShouldUsePayAtPickup() {
		Order order = createValidOrder("Pickup");
		order.setQuantity(2);

		Order saved = orderService.createCheckoutOrder(order, "PAY_AT_PICKUP", "pickup-test-token");

		assertNotNull(saved.getId());
		assertNotNull(saved.getOrderNumber());
		assertEquals("Pay at Pickup", saved.getPaymentMethod());
		assertEquals("Payment Pending", saved.getPaymentStatus());
		assertEquals("Order Placed", saved.getStatus());

		assertEquals(new BigDecimal("49.98"), saved.getSubtotal());
		assertEquals(new BigDecimal("0.00"), saved.getDeliveryFee());
		assertEquals(new BigDecimal("6.50"), saved.getHstAmount());
		assertEquals(new BigDecimal("56.48"), saved.getTotalAmount());
	}

	// Delivery orders cannot use Pay at Pickup.
	@Test
	void deliveryShouldRejectPayAtPickup() {
		Order order = createValidDeliveryOrder();

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> orderService.createCheckoutOrder(order, "PAY_AT_PICKUP", "delivery-pickup-token"));

		assertEquals("GTA delivery requires online payment.", exception.getMessage());
	}

	// Delivery order should accept online card payment.
	@Test
	void deliveryShouldAllowOnlinePayment() {
		Order order = createValidDeliveryOrder();

		Order saved = orderService.createCheckoutOrder(order, "ONLINE_CARD", "delivery-online-token");

		assertEquals("Online Card", saved.getPaymentMethod());
		assertEquals("Payment Pending", saved.getPaymentStatus());
		assertEquals("Awaiting Payment", saved.getStatus());

		assertEquals(new BigDecimal("24.99"), saved.getSubtotal());
		assertEquals(new BigDecimal("10.00"), saved.getDeliveryFee());
		assertEquals(new BigDecimal("4.55"), saved.getHstAmount());
		assertEquals(new BigDecimal("39.54"), saved.getTotalAmount());
	}

	// Reusing the same checkout token must not create a duplicate order.
	@Test
	void duplicateCheckoutTokenShouldNotCreateSecondOrder() {
		long before = orderRepository.count();

		Order firstOrder = createValidOrder("Pickup");
		Order firstSaved = orderService.createCheckoutOrder(firstOrder, "PAY_AT_PICKUP", "duplicate-token");
		long afterFirst = orderRepository.count();
		Order secondOrder = createValidOrder("Pickup");
		Order secondSaved = orderService.createCheckoutOrder(secondOrder, "PAY_AT_PICKUP", "duplicate-token");
		assertEquals(before + 1, afterFirst);
		assertEquals(afterFirst, orderRepository.count());
		assertEquals(firstSaved.getId(), secondSaved.getId());
	}

	// Gift delivery information should be stored with the order.
	@Test
	void giftOrderShouldSaveRecipientInformation() {
		Order order = createValidDeliveryOrder();

		order.setGiftOrder(true);
		order.setRecipientName("Gift Recipient");
		order.setRecipientPhone("4165551234");
		order.setGiftMessage("Happy Birthday!");
		order.setGiftInstructions("Please call on arrival.");

		Order saved = orderService.createCheckoutOrder(order, "ONLINE_CARD", "gift-order-token");

		assertEquals(true, saved.isGiftOrder());
		assertEquals("Gift Recipient", saved.getRecipientName());
		assertEquals("4165551234", saved.getRecipientPhone());
		assertEquals("Happy Birthday!", saved.getGiftMessage());
		assertEquals("Please call on arrival.", saved.getGiftInstructions());
	}

	// Gift delivery requires a valid recipient phone number.
	@Test
	void giftDeliveryShouldRejectInvalidRecipientPhone() {
		Order order = createValidDeliveryOrder();

		order.setGiftOrder(true);
		order.setRecipientName("Gift Recipient");
		order.setRecipientPhone("123");

		assertThrows(IllegalArgumentException.class,
				() -> orderService.createCheckoutOrder(order, "ONLINE_CARD", "invalid-gift-phone-token"));
	}

	// Cancelling an unpaid online payment should update both statuses.
	@Test
	void cancelledPaymentShouldUpdateOrderStatus() throws Exception {
		Order order = createValidOrder("Pickup");

		Order saved = orderService.createCheckoutOrder(order, "ONLINE_CARD", "cancel-payment-token");
        String sessionId = "cs_test_expired";
        orderService.saveStripeSession(saved.getId(), sessionId);
        Session expired = new Session();
        expired.setId(sessionId);
        expired.setStatus("expired");
        expired.setPaymentStatus("unpaid");
        expired.setCurrency("cad");
        expired.setAmountTotal(saved.getTotalAmount().movePointRight(2).longValueExact());
        expired.setMetadata(Map.of("orderId", saved.getId().toString()));
        doReturn(expired).when(paymentService).retrieveSession(sessionId);

		Order cancelled = orderService.cancelPayment(saved.getOrderNumber()).orElseThrow();
		assertEquals("Payment Cancelled", cancelled.getPaymentStatus());
		assertEquals("Payment Cancelled", cancelled.getStatus());
	}

	private Order createValidOrder(String orderMethod) {
		Order order = new Order();

		order.setIcingColor("Blue");
		order.setCookieMessage("Testing CookieGram");
		order.setQuantity(1);
		order.setOrderMethod(orderMethod);

		order.setRequiredDate(TestFixtures.futureDate());
		order.setRequiredTime("12:00");

		order.setFirstName("Test");
		order.setLastName("Customer");
		order.setEmail("test@cookiegram.com");
		order.setPhone("4165551234");

		return order;
	}

	private Order createValidDeliveryOrder() {
		Order order = createValidOrder("GTA Delivery");

		order.setDeliveryStreet("123 King Street West");
		order.setDeliveryUnit("");
		order.setDeliveryCity("Toronto");
		order.setDeliveryProvince("Ontario");
		order.setDeliveryPostalCode("M5V 3A8");

		return order;
	}
}