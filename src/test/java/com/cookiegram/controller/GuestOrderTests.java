package com.cookiegram.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import com.cookiegram.TestFixtures;
import com.cookiegram.service.PaymentService;
import com.stripe.model.checkout.Session;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.mockito.Mockito.doReturn;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.cookiegram.model.Order;
import com.cookiegram.repository.OrderRepository;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:guestordertest;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@Transactional
class GuestOrderTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private OrderRepository orderRepository;
    @MockitoSpyBean private PaymentService paymentService;

	// Guest should be able to submit a complete pickup order
	@Test
	void guestShouldSubmitPickupOrder() throws Exception {

		long ordersBefore = orderRepository.count();

		mockMvc.perform(post("/guest/order").with(csrf()).param("icingColor", "Blue")
				.param("cookieMessage", "Happy Birthday!").param("quantity", "2").param("orderMethod", "Pickup")
				.param("requiredDate", TestFixtures.futureDate().toString()).param("firstName", "Test").param("lastName", "Customer")
				.param("requiredTime", "12:00")
				.param("paymentMethod", "PAY_AT_PICKUP")
				.param("email", "guesttest@cookiegram.com").param("phone", "4165551234"))
				.andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("/order-confirmation?orderNumber=*"));

		assertEquals(ordersBefore + 1, orderRepository.count());
	}

	// Submitted personalization information should be saved
	@Test
	void guestOrderShouldSavePersonalization() throws Exception {

		mockMvc.perform(post("/guest/order").with(csrf()).param("icingColor", "Blue")
				.param("occasion", "Birthday").param("cookieMessage", "Congratulations!").param("quantity", "3").param("orderMethod", "Pickup")
				.param("requiredDate", TestFixtures.futureDate().toString()).param("firstName", "Test").param("lastName", "Customer")
				.param("requiredTime", "12:00")
				.param("paymentMethod", "PAY_AT_PICKUP")
				.param("email", "personalization@cookiegram.com").param("phone", "4165551234"))
				.andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("/order-confirmation?orderNumber=*"));

		List<Order> orders = orderRepository.findAll();

		Order savedOrder = orders.stream().filter(order -> "personalization@cookiegram.com".equals(order.getEmail()))
				.findFirst().orElseThrow();

		assertEquals("Blue", savedOrder.getIcingColor());
        assertEquals("Birthday", savedOrder.getOccasion());
		assertEquals("Congratulations!", savedOrder.getCookieMessage());
		assertEquals(3, savedOrder.getQuantity());
		assertEquals("Pickup", savedOrder.getOrderMethod());
	}

	// Delivery order should be saved with the delivery method
	@Test
	void guestShouldSubmitDeliveryOrder() throws Exception {
        // Replace only the external provider call; the order and session are persisted normally.
        Session session = new Session();
        session.setId("cs_test_guest_delivery");
        session.setUrl("https://checkout.stripe.com/test-session");
        doReturn(session).when(paymentService).createCheckoutSession(any(Order.class));

		mockMvc.perform(post("/guest/order").with(csrf()).param("icingColor", "Pink")
				.param("cookieMessage", "Best Wishes!").param("quantity", "1").param("orderMethod", "GTA Delivery")
				.param("requiredDate", TestFixtures.futureDate().toString()).param("firstName", "Test").param("lastName", "Customer")
				.param("requiredTime", "12:00")
				.param("paymentMethod", "ONLINE_CARD")
				.param("deliveryStreet", "123 King Street West")
				.param("deliveryUnit", "")
				.param("deliveryCity", "Toronto")
				.param("deliveryProvince", "Ontario")
				.param("deliveryPostalCode", "M5V 3A8")
				.param("email", "deliverytest@cookiegram.com").param("phone", "4165551234"))
				.andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("https://checkout.stripe.com/test-session"));

		Order savedOrder = orderRepository.findAll().stream()
				.filter(order -> "deliverytest@cookiegram.com".equals(order.getEmail())).findFirst().orElseThrow();

		assertEquals("GTA Delivery", savedOrder.getOrderMethod());
        assertEquals("cs_test_guest_delivery", savedOrder.getStripeSessionId());
		assertTrue(savedOrder.getDeliveryFee().compareTo(new java.math.BigDecimal("10.00")) == 0);
	}
}