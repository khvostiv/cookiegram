package com.cookiegram.controller;

import com.cookiegram.TestFixtures;
import com.cookiegram.model.Staff;
import com.cookiegram.repository.StaffRepository;
import com.cookiegram.repository.CustomerRepository;
import com.cookiegram.repository.OrderRepository;
import com.cookiegram.service.OrderService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.transaction.annotation.Transactional;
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
@Transactional
class BakerTests {

	@Autowired
	private MockMvc mockMvc;
    @Autowired private StaffRepository staffRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private OrderService orderService;
    @Autowired private OrderRepository orderRepository;

    private MockHttpSession staffSession() throws Exception {
        Staff member = TestFixtures.staff(staffRepository, passwordEncoder, "BAKER");
        return TestFixtures.login(mockMvc, member.getEmail(), "BAKER");
    }

    private MockHttpSession customerSession() throws Exception {
        var customer = TestFixtures.customer(customerRepository, passwordEncoder);
        return TestFixtures.login(mockMvc, customer.getEmail(), "CUSTOMER");
    }


	// Baker login page should be public
	@Test
	void bakerLoginPageShouldLoad() throws Exception {

		mockMvc.perform(get("/baker-login")).andExpect(status().isOk());
	}

	// Baker should be able to login successfully
	@Test
	void bakerLoginShouldWork() throws Exception {

		Staff baker = TestFixtures.staff(staffRepository, passwordEncoder, "BAKER");
        mockMvc.perform(formLogin().user(baker.getEmail()).password(TestFixtures.PASSWORD))
				.andExpect(authenticated().withRoles("BAKER")).andExpect(redirectedUrl("/baker"));
	}

	// Baker should be able to open Baker Dashboard
	@Test
	void bakerDashboardShouldLoad() throws Exception {

		mockMvc.perform(get("/baker").session(staffSession())).andExpect(status().isOk());
	}

	// Baker should be able to view order preparation details
	@Test
	void bakerOrderDetailsShouldLoad() throws Exception {
        Staff baker = TestFixtures.staff(staffRepository, passwordEncoder, "BAKER");
        var order = TestFixtures.pickup(orderService);
        order.setBakerStaffId(baker.getId());
        orderRepository.saveAndFlush(order);
        var session = TestFixtures.login(mockMvc, baker.getEmail(), "BAKER");

		mockMvc.perform(get("/baker/order").param("id", order.getId().toString()).session(session))
				.andExpect(status().isOk());
	}

	// Baker should be able to open update preparation status page
	@Test
	void bakerOrderStatusShouldLoad() throws Exception {
        Staff baker = TestFixtures.staff(staffRepository, passwordEncoder, "BAKER");
        var order = TestFixtures.pickup(orderService);
        order.setBakerStaffId(baker.getId());
        orderRepository.saveAndFlush(order);
        var session = TestFixtures.login(mockMvc, baker.getEmail(), "BAKER");

		mockMvc.perform(get("/baker/order/status").param("id", order.getId().toString()).session(session))
				.andExpect(status().isOk());
	}

    @Test
    void bakerShouldNotAccessUnassignedOrder() throws Exception {
        var order = TestFixtures.pickup(orderService);
        mockMvc.perform(get("/baker/order").param("id", order.getId().toString())
                .session(staffSession())).andExpect(status().isNotFound());
    }

	// Customer should not access Baker Dashboard
	@Test
	void customerShouldNotAccessBakerDashboard() throws Exception {

		mockMvc.perform(get("/baker").session(customerSession()))
				.andExpect(status().isForbidden());
	}

	// User who is not logged in should be redirected to login
	@Test
	void unauthenticatedUserShouldBeRedirectedToLogin() throws Exception {

		mockMvc.perform(get("/baker")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
	}
}