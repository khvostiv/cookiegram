package com.cookiegram.controller;

import com.cookiegram.config.StaffAccessFilter;
import com.cookiegram.model.Order;
import com.cookiegram.model.Staff;
import com.cookiegram.repository.StaffRepository;
import com.cookiegram.service.OrderService;
import com.cookiegram.support.CookieGramTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(CookieGramTestData.class)
@Transactional
class OrderManagementTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private StaffRepository staffRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private OrderService orderService;

    private Staff owner;
    private Order order;

    @BeforeEach
    void setUp() {
        owner = staffRepository.findByEmailIgnoreCase("ci-owner@cookiegram.test")
                .orElseGet(Staff::new);
        owner.setFirstName("CI");
        owner.setLastName("Owner");
        owner.setEmail("ci-owner@cookiegram.test");
        owner.setPassword(passwordEncoder.encode("TestOwner123!"));
        owner.setRole("OWNER");
        owner.setActive(true);
        owner = staffRepository.saveAndFlush(owner);

        Order newOrder = new Order();
        newOrder.setIcingColor("Blue");
        newOrder.setCookieMessage("Owner dashboard test");
        newOrder.setQuantity(1);
        newOrder.setOrderMethod("Pickup");
        newOrder.setRequiredDate(LocalDate.now().plusDays(7));
        newOrder.setFirstName("Test");
        newOrder.setLastName("Customer");
        newOrder.setEmail("owner-order@cookiegram.test");
        newOrder.setPhone("4165551234");
        order = orderService.createGuestOrder(newOrder);
    }

    private MockHttpServletRequestBuilder ownerGet(String path) {
        return get(path)
                .with(user(owner.getEmail()).roles("OWNER"))
                .sessionAttr(StaffAccessFilter.SESSION_STAMP,
                        StaffAccessFilter.securityStamp(owner));
    }

    @Test
    void ownerDashboardShouldLoad() throws Exception {
        mockMvc.perform(ownerGet("/owner")).andExpect(status().isOk());
    }

    @Test
    void ownerOrderDetailsShouldLoad() throws Exception {
        mockMvc.perform(ownerGet("/owner/order")
                        .param("id", order.getId().toString()))
                .andExpect(status().isOk());
    }

    @Test
    void ownerOrderStatusPageShouldLoad() throws Exception {
        mockMvc.perform(ownerGet("/owner/order/status")
                        .param("id", order.getId().toString()))
                .andExpect(status().isOk());
    }

    @Test
    void customerShouldNotAccessOwnerDashboard() throws Exception {
        mockMvc.perform(get("/owner")
                .with(user("customer@cookiegram.com").roles("CUSTOMER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerShouldNotAccessOwnerOrderDetails() throws Exception {
        mockMvc.perform(get("/owner/order")
                .param("id", order.getId().toString())
                .with(user("customer@cookiegram.com").roles("CUSTOMER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerShouldNotAccessOwnerOrderStatus() throws Exception {
        mockMvc.perform(get("/owner/order/status")
                .param("id", order.getId().toString())
                .with(user("customer@cookiegram.com").roles("CUSTOMER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void unauthenticatedUserShouldBeRedirectedToLogin() throws Exception {
        mockMvc.perform(get("/owner"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }
}
