package com.cookiegram.service;

import com.cookiegram.support.CookieGramTestData;
import org.springframework.context.annotation.Import;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import com.cookiegram.model.Order;

@SpringBootTest
@Transactional
@Import(CookieGramTestData.class)
class OrderServiceTests {

	@Autowired
	private OrderService orderService;

	// Pickup orders should not have a delivery fee
	@Test
	void pickupOrderShouldHaveNoDeliveryFee() {
		Order order = createTestOrder("Pickup");
		Order savedOrder = orderService.createGuestOrder(order);
		assertEquals(0, savedOrder.getDeliveryFee().compareTo(BigDecimal.ZERO));
	}

	// GTA delivery should add a $10 delivery fee
	@Test
	void deliveryOrderShouldHaveTenDollarDeliveryFee() {
		Order order = createTestOrder("GTA Delivery");
		Order savedOrder = orderService.createGuestOrder(order);
		assertEquals(new BigDecimal("10.00"), savedOrder.getDeliveryFee());
	}

	// New guest orders should have default product information
	@Test
	void guestOrderShouldHaveDefaultValues() {
		Order order = createTestOrder("Order Placed");
		Order savedOrder = orderService.createGuestOrder(order);
		assertEquals("Chocolate Chip Cookie Pizza", savedOrder.getProductName());
		assertEquals("Order Placed", savedOrder.getStatus());
		assertEquals(new BigDecimal("24.99"), savedOrder.getUnitPrice());
		assertEquals("Not specified", savedOrder.getRequiredTime());
	}

	// Every saved guest order should receive an order number
	@Test
	void guestOrderShouldGenerateOrderNumber() {
		Order order = createTestOrder("Pickup");
		Order savedOrder = orderService.createGuestOrder(order);
		assertNotNull(savedOrder.getId());
		assertNotNull(savedOrder.getOrderNumber());
		assertTrue(savedOrder.getOrderNumber().startsWith("CG-"));
	}

	// Helper method used by the tests above
	private Order createTestOrder(String orderMethod) {
		Order order = new Order();
		order.setIcingColor("Pink");
		order.setCookieMessage("Happy Birthday!");
		order.setQuantity(1);
		order.setOrderMethod(orderMethod);
		order.setRequiredDate(LocalDate.now().plusDays(2));
		order.setFirstName("Test");
		order.setLastName("Customer");
		order.setEmail("test@cookiegram.com");
		order.setPhone("1234567890");
		return order;
	}
}