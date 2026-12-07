package com.cookiegram.controller;

import com.cookiegram.support.CookieGramTestData;
import org.springframework.context.annotation.Import;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import com.cookiegram.model.Order;
import com.cookiegram.service.OrderService;

@SpringBootTest
@AutoConfigureMockMvc
@Import(CookieGramTestData.class)
class CookieOrderingTests {

	@Autowired 
	private OrderService orderService;
	
	@Autowired
	private MockMvc mockMvc;

	// Cookie details page should open
	@Test
	void cookieDetailsPageShouldLoad() throws Exception {
		mockMvc.perform(get("/cookie-details")).andExpect(status().isOk());
	}

	// Cart page should open
	@Test
	void cartPageShouldLoad() throws Exception {
		mockMvc.perform(get("/cart")).andExpect(status().isOk());
	}

	// Pickup / Delivery page should open
	@Test
	void pickupDeliveryPageShouldLoad() throws Exception {
		mockMvc.perform(get("/pickup-delivery")).andExpect(status().isOk());
	}

	// Customer information page should open
	@Test
	void customerInfoPageShouldLoad() throws Exception {
		mockMvc.perform(get("/customer-information")).andExpect(status().isOk());
	}

	// Review / Checkout page should open
	@Test
	void reviewPageShouldLoad() throws Exception {
		mockMvc.perform(get("/order-review")).andExpect(status().isOk());
	}

	// Confirmation page should open
	@Test
	void confirmationPageShouldLoad() throws Exception {
		Order order = new Order();
		order.setQuantity(1);
		order.setOrderMethod("Pickup");
		
		Order savedOrder = orderService.createGuestOrder(order);
		
		mockMvc.perform(get("/order-confirmation")
				.param("orderNumber", savedOrder.getOrderNumber()))
				.andExpect(status().isOk());
	}
}