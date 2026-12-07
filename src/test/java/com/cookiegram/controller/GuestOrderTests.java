package com.cookiegram.controller;

import com.cookiegram.support.CookieGramTestData;
import org.springframework.context.annotation.Import;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.cookiegram.model.Order;
import com.cookiegram.repository.OrderRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(CookieGramTestData.class)
class GuestOrderTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private OrderRepository orderRepository;

	// Guest should be able to submit a complete pickup order
	@Test
	void guestShouldSubmitPickupOrder() throws Exception {

		long ordersBefore = orderRepository.count();

		mockMvc.perform(post("/guest/order").with(csrf()).param("icingColor", "Blue")
				.param("cookieMessage", "Happy Birthday!").param("quantity", "2").param("orderMethod", "Pickup")
				.param("requiredDate", LocalDate.now().plusDays(7).toString()).param("firstName", "Test").param("lastName", "Customer")
				.param("requiredTime", "12:00")
				.param("paymentMethod", "PAY_AT_PICKUP")
				.param("email", "guesttest@cookiegram.com").param("phone", "1234567890"))
				.andExpect(status().is3xxRedirection());

		assertEquals(ordersBefore + 1, orderRepository.count());
	}

	// Submitted personalization information should be saved
	@Test
	void guestOrderShouldSavePersonalization() throws Exception {

		mockMvc.perform(post("/guest/order").with(csrf()).param("icingColor", "Blue")
				.param("cookieMessage", "Congratulations!").param("quantity", "3").param("orderMethod", "Pickup")
				.param("requiredDate", LocalDate.now().plusDays(7).toString()).param("firstName", "Test").param("lastName", "Customer")
				.param("requiredTime", "12:00")
				.param("paymentMethod", "PAY_AT_PICKUP")
				.param("email", "personalization@cookiegram.com").param("phone", "1234567890"))
				.andExpect(status().is3xxRedirection());

		List<Order> orders = orderRepository.findAll();

		Order savedOrder = orders.stream().filter(order -> "personalization@cookiegram.com".equals(order.getEmail()))
				.findFirst().orElseThrow();

		assertEquals("Blue", savedOrder.getIcingColor());
		assertEquals("Congratulations!", savedOrder.getCookieMessage());
		assertEquals(3, savedOrder.getQuantity());
		assertEquals("Pickup", savedOrder.getOrderMethod());
	}

	// Delivery order should be saved with the delivery method
	@Test
	void guestShouldSubmitDeliveryOrder() throws Exception {

		mockMvc.perform(post("/guest/order").with(csrf()).param("icingColor", "Pink")
				.param("cookieMessage", "Best Wishes!").param("quantity", "1").param("orderMethod", "GTA Delivery")
				.param("requiredDate", LocalDate.now().plusDays(7).toString()).param("firstName", "Test").param("lastName", "Customer")
				.param("requiredTime", "12:00")
				.param("paymentMethod", "ONLINE_CARD")
				.param("deliveryStreet", "123 King Street West")
				.param("deliveryUnit", "")
				.param("deliveryCity", "Toronto")
				.param("deliveryProvince", "Ontario")
				.param("deliveryPostalCode", "M5V 3A8")
				.param("email", "deliverytest@cookiegram.com").param("phone", "1234567890"))
				.andExpect(status().is3xxRedirection());

		Order savedOrder = orderRepository.findAll().stream()
				.filter(order -> "deliverytest@cookiegram.com".equals(order.getEmail())).findFirst().orElseThrow();

		assertEquals("GTA Delivery", savedOrder.getOrderMethod());
		assertTrue(savedOrder.getDeliveryFee().compareTo(new java.math.BigDecimal("10.00")) == 0);
	}
}