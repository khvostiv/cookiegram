package com.cookiegram.config;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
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
class SecurityConfigTests {

    @Autowired
    private MockMvc mockMvc;


    // Public home page should open without login
    @Test
    void homePageShouldBePublic() throws Exception {

        mockMvc.perform(get("/"))
            .andExpect(status().isOk());
    }


    // Customer should be able to login successfully
    @Test
    void customerLoginShouldWork() throws Exception {

        mockMvc.perform(formLogin()
                .user("customer@cookiegram.com")
                .password("Customer123!"))
            .andExpect(authenticated().withRoles("CUSTOMER"))
            .andExpect(redirectedUrl("/customer"));
    }


    // Owner should be able to login successfully
    @Test
    void ownerLoginShouldWork() throws Exception {

        mockMvc.perform(formLogin()
                .user("owner@cookiegram.com")
                .password("Owner123!"))
            .andExpect(authenticated().withRoles("OWNER"))
            .andExpect(redirectedUrl("/owner"));
    }


    // Wrong password should not allow login
    @Test
    void invalidLoginShouldFail() throws Exception {

        mockMvc.perform(formLogin()
                .user("customer@cookiegram.com")
                .password("wrongPassword"))
            .andExpect(unauthenticated())
            .andExpect(redirectedUrl("/login?error"));
    }


    // Customer must not be able to enter the Owner area
    @Test
    void customerShouldNotAccessOwnerPage() throws Exception {

        mockMvc.perform(
                get("/owner")
                .with(user("customer@cookiegram.com")
                .roles("CUSTOMER")))
            .andExpect(status().isForbidden());
    }


    // Owner should be able to access the Owner dashboard
    @Test
    void ownerShouldAccessOwnerPage() throws Exception {

        mockMvc.perform(
                get("/owner")
                .with(user("owner@cookiegram.com")
                .roles("OWNER")))
            .andExpect(status().isOk());
    }


    // Guest should be able to access the cookie ordering flow
    @Test
    void guestShouldAccessCookieDetails() throws Exception {

        mockMvc.perform(get("/cookie-details"))
            .andExpect(status().isOk());
    }


    // Guest should be able to access the cart
    @Test
    void guestShouldAccessCart() throws Exception {

        mockMvc.perform(get("/cart"))
            .andExpect(status().isOk());
    }
}