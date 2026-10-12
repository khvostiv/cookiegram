package com.cookiegram.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class OrderManagementTests {

    @Autowired
    private MockMvc mockMvc;


    // Owner should be able to open the Order Management Dashboard
    @Test
    void ownerDashboardShouldLoad() throws Exception {

        mockMvc.perform(
                get("/owner")
                    .with(user("owner@cookiegram.com").roles("OWNER")))
            .andExpect(status().isOk());
    }


    // Owner should be able to open Order Details
    @Test
    void ownerOrderDetailsShouldLoad() throws Exception {

        mockMvc.perform(
                get("/owner/order")
                    .param("id", "1")
                    .with(user("owner@cookiegram.com").roles("OWNER")))
            .andExpect(status().isOk());
    }


    // Owner should be able to open Update Order Status
    @Test
    void ownerOrderStatusPageShouldLoad() throws Exception {

        mockMvc.perform(
                get("/owner/order/status")
                .param("id", "1")
                    .with(user("owner@cookiegram.com").roles("OWNER")))
            .andExpect(status().isOk());
    }


    // Customer should not be able to access Owner Dashboard
    @Test
    void customerShouldNotAccessOwnerDashboard() throws Exception {

        mockMvc.perform(
                get("/owner")
                    .with(user("customer@cookiegram.com").roles("CUSTOMER")))
            .andExpect(status().isForbidden());
    }


    // Customer should not be able to access Owner Order Details
    @Test
    void customerShouldNotAccessOwnerOrderDetails() throws Exception {

        mockMvc.perform(
                get("/owner/order")
                    .param("id", "1")
                    .with(user("customer@cookiegram.com").roles("CUSTOMER")))
            .andExpect(status().isForbidden());
    }


    // Customer should not be able to access Order Status page
    @Test
    void customerShouldNotAccessOwnerOrderStatus() throws Exception {

        mockMvc.perform(
                get("/owner/order/status")
                .param("id", "1")
                    .with(user("customer@cookiegram.com").roles("CUSTOMER")))
            .andExpect(status().isForbidden());
    }


    // User who is not logged in should be redirected to login
    @Test
    void unauthenticatedUserShouldBeRedirectedToLogin() throws Exception {

        mockMvc.perform(get("/owner"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login"));
    }
}