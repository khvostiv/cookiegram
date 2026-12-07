package com.cookiegram.controller;

import com.cookiegram.config.StaffAccessFilter;
import com.cookiegram.model.Order;
import com.cookiegram.model.Staff;
import com.cookiegram.repository.OrderRepository;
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

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(CookieGramTestData.class)
@Transactional
class BakerTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private StaffRepository staffRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private OrderService orderService;
    @Autowired private OrderRepository orderRepository;

    private Staff baker;
    private Order assignedOrder;

    @BeforeEach
    void setUp() {
        baker = staffRepository.findByEmailIgnoreCase("ci-baker@cookiegram.test")
                .orElseGet(Staff::new);
        baker.setFirstName("CI");
        baker.setLastName("Baker");
        baker.setEmail("ci-baker@cookiegram.test");
        baker.setPassword(passwordEncoder.encode("TestBaker123!"));
        baker.setRole("BAKER");
        baker.setActive(true);
        baker = staffRepository.saveAndFlush(baker);

        Order order = new Order();
        order.setIcingColor("Pink");
        order.setCookieMessage("Baker preparation test");
        order.setQuantity(1);
        order.setOrderMethod("Pickup");
        order.setRequiredDate(LocalDate.now().plusDays(7));
        order.setFirstName("Test");
        order.setLastName("Customer");
        order.setEmail("baker-order@cookiegram.test");
        order.setPhone("4165551234");
        assignedOrder = orderService.createGuestOrder(order);
        assignedOrder.setBakerStaffId(baker.getId());
        assignedOrder = orderRepository.saveAndFlush(assignedOrder);
    }

    private MockHttpServletRequestBuilder bakerGet(String path) {
        return get(path)
                .with(user(baker.getEmail()).roles("BAKER"))
                .sessionAttr(StaffAccessFilter.SESSION_STAMP,
                        StaffAccessFilter.securityStamp(baker));
    }

    @Test
    void bakerLoginPageShouldLoad() throws Exception {
        mockMvc.perform(get("/baker-login")).andExpect(status().isOk());
    }

    @Test
    void bakerLoginShouldWork() throws Exception {
        mockMvc.perform(formLogin()
                .user(baker.getEmail()).password("TestBaker123!"))
                .andExpect(authenticated().withRoles("BAKER"))
                .andExpect(redirectedUrl("/baker"));
    }

    @Test
    void bakerDashboardShouldLoad() throws Exception {
        mockMvc.perform(bakerGet("/baker")).andExpect(status().isOk());
    }

    @Test
    void bakerOrderDetailsShouldLoad() throws Exception {
        mockMvc.perform(bakerGet("/baker/order")
                        .param("id", assignedOrder.getId().toString()))
                .andExpect(status().isOk());
    }

    @Test
    void bakerOrderStatusShouldLoad() throws Exception {
        mockMvc.perform(bakerGet("/baker/order/status")
                        .param("id", assignedOrder.getId().toString()))
                .andExpect(status().isOk());
    }

    @Test
    void customerShouldNotAccessBakerDashboard() throws Exception {
        mockMvc.perform(get("/baker")
                .with(user("customer@cookiegram.com").roles("CUSTOMER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void unauthenticatedUserShouldBeRedirectedToLogin() throws Exception {
        mockMvc.perform(get("/baker"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }
}
