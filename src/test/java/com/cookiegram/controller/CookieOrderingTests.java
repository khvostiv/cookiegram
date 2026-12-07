package com.cookiegram.controller;

import com.cookiegram.support.CookieGramTestData;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(CookieGramTestData.class)
class CookieOrderingTests {

    @Autowired private MockMvc mockMvc;

    @Test
    void cookieDetailsPageShouldLoad() throws Exception {
        mockMvc.perform(get("/cookie-details")).andExpect(status().isOk());
    }

    @Test
    void cartPageShouldLoad() throws Exception {
        mockMvc.perform(get("/cart")).andExpect(status().isOk());
    }

    @Test
    void pickupDeliveryPageShouldLoad() throws Exception {
        mockMvc.perform(get("/pickup-delivery")).andExpect(status().isOk());
    }

    @Test
    void customerInfoPageShouldLoad() throws Exception {
        mockMvc.perform(get("/customer-information")).andExpect(status().isOk());
    }

    @Test
    void reviewPageShouldLoad() throws Exception {
        mockMvc.perform(get("/order-review")).andExpect(status().isOk());
    }

    @Test
    void confirmationPageShouldLoad() throws Exception {
        // The confirmation is private to the browser session that submitted
        // the guest order; creating an order directly would bypass this check.
        MvcResult checkout = mockMvc.perform(post("/guest/order").with(csrf())
                .param("icingColor", "Blue")
                .param("cookieMessage", "Confirmation test")
                .param("quantity", "1")
                .param("orderMethod", "Pickup")
                .param("requiredDate", LocalDate.now().plusDays(7).toString())
                .param("requiredTime", "12:00")
                .param("firstName", "Test")
                .param("lastName", "Guest")
                .param("email", "confirmation@cookiegram.test")
                .param("phone", "4165551234")
                .param("paymentMethod", "PAY_AT_PICKUP"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        String redirect = checkout.getResponse().getRedirectedUrl();
        assertNotNull(redirect);
        assertTrue(redirect.startsWith("/order-confirmation?orderNumber="));

        HttpSession guestSession = checkout.getRequest().getSession(false);
        assertNotNull(guestSession);

        String orderNumber = redirect.substring(
                "/order-confirmation?orderNumber=".length());

        mockMvc.perform(get("/order-confirmation")
                .param("orderNumber", orderNumber)
                .session((MockHttpSession) guestSession))
                .andExpect(status().isOk());
    }
}
