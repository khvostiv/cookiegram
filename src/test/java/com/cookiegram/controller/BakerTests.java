package com.cookiegram.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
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
class BakerTests {

    @Autowired
    private MockMvc mockMvc;


    // Baker login page should be public
    @Test
    void bakerLoginPageShouldLoad() throws Exception {

        mockMvc.perform(get("/baker-login"))
            .andExpect(status().isOk());
    }


    // Baker should be able to login successfully
    @Test
    void bakerLoginShouldWork() throws Exception {

        mockMvc.perform(
                formLogin()
                    .user("baker@cookiegram.com")
                    .password("Baker123!"))
            .andExpect(authenticated().withRoles("BAKER"))
            .andExpect(redirectedUrl("/baker"));
    }


    // Baker should be able to open Baker Dashboard
    @Test
    void bakerDashboardShouldLoad() throws Exception {

        mockMvc.perform(
                get("/baker")
                .with(user("baker@cookiegram.com").roles("BAKER")))
            .andExpect(status().isOk());
    }


    // Baker should be able to view order preparation details
    @Test
    void bakerOrderDetailsShouldLoad() throws Exception {

        mockMvc.perform(
        		get("/baker/order")
        	    .param("id", "1")
        	    .with(user("baker@cookiegram.com").roles("BAKER")))
            .andExpect(status().isOk());
    }


    // Baker should be able to open update preparation status page
    @Test
    void bakerOrderStatusShouldLoad() throws Exception {

        mockMvc.perform(
                get("/baker/order/status")
                .param("id", "1")
                .with(user("baker@cookiegram.com").roles("BAKER")))
            .andExpect(status().isOk());
    }


    // Customer should not access Baker Dashboard
    @Test
    void customerShouldNotAccessBakerDashboard() throws Exception {

        mockMvc.perform(
                get("/baker")
                .with(user("customer@cookiegram.com").roles("CUSTOMER")))
            .andExpect(status().isForbidden());
    }


    // User who is not logged in should be redirected to login
    @Test
    void unauthenticatedUserShouldBeRedirectedToLogin() throws Exception {

        mockMvc.perform(get("/baker"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login"));
    }
}