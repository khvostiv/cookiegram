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
class OrderManagementTests {

	@Autowired
	private MockMvc mockMvc;
    @Autowired private StaffRepository staffRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private OrderService orderService;
    @Autowired private OrderRepository orderRepository;

    private MockHttpSession staffSession() throws Exception {
        Staff member = TestFixtures.staff(staffRepository, passwordEncoder, "OWNER");
        return TestFixtures.login(mockMvc, member.getEmail(), "OWNER");
    }

    private MockHttpSession customerSession() throws Exception {
        var customer = TestFixtures.customer(customerRepository, passwordEncoder);
        return TestFixtures.login(mockMvc, customer.getEmail(), "CUSTOMER");
    }


	// Owner should be able to open the Order Management Dashboard
	@Test
	void ownerDashboardShouldLoad() throws Exception {

		mockMvc.perform(get("/owner").session(staffSession())).andExpect(status().isOk());
	}

	// Owner should be able to open Order Details
	@Test
	void ownerOrderDetailsShouldLoad() throws Exception {
        var order = TestFixtures.pickup(orderService);
		mockMvc.perform(get("/owner/order").param("id", order.getId().toString()).session(staffSession()))
				.andExpect(status().isOk());
	}

	// Owner should be able to open Update Order Status
	@Test
	void ownerOrderStatusPageShouldLoad() throws Exception {
        var order = TestFixtures.pickup(orderService);
		mockMvc.perform(get("/owner/order/status").param("id", order.getId().toString()).session(staffSession()))
				.andExpect(status().isOk());
	}

	// Customer should not be able to access Owner Dashboard
	@Test
	void customerShouldNotAccessOwnerDashboard() throws Exception {

		mockMvc.perform(get("/owner").session(customerSession()))
				.andExpect(status().isForbidden());
	}

	// Customer should not be able to access Owner Order Details
	@Test
	void customerShouldNotAccessOwnerOrderDetails() throws Exception {

		mockMvc.perform(get("/owner/order").param("id", "1").session(customerSession()))
				.andExpect(status().isForbidden());
	}

	// Customer should not be able to access Order Status page
	@Test
	void customerShouldNotAccessOwnerOrderStatus() throws Exception {

		mockMvc.perform(
				get("/owner/order/status").param("id", "1").session(customerSession()))
				.andExpect(status().isForbidden());
	}

	// User who is not logged in should be redirected to login
	@Test
	void unauthenticatedUserShouldBeRedirectedToLogin() throws Exception {

		mockMvc.perform(get("/owner")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
	}
}