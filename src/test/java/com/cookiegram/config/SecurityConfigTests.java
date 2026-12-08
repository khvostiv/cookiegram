package com.cookiegram.config;

import com.cookiegram.TestFixtures;
import org.springframework.transaction.annotation.Transactional;
import com.cookiegram.model.Staff;
import com.cookiegram.repository.StaffRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.cookiegram.model.Customer;
import com.cookiegram.repository.CustomerRepository;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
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
class SecurityConfigTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private CustomerRepository customerRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;
	@Autowired
	private StaffRepository staffRepository;

	// Public home page should open without login
	@Test
	void homePageShouldBePublic() throws Exception {

		mockMvc.perform(get("/")).andExpect(status().isOk());
	}

	// Customer should be able to login successfully
	@Test
	void customerLoginShouldWork() throws Exception {

		Customer customer = customerRepository.findByEmailIgnoreCase("testcustomer@cookiegram.test")
				.orElseGet(Customer::new);

		customer.setFirstName("Test");
		customer.setLastName("Customer");
		customer.setEmail("testcustomer@cookiegram.test");
		customer.setPassword(passwordEncoder.encode("TestCustomer123!"));

		customerRepository.save(customer);

		mockMvc.perform(formLogin().user("testcustomer@cookiegram.test").password("TestCustomer123!"))
				.andExpect(authenticated().withRoles("CUSTOMER")).andExpect(redirectedUrl("/customer"));
	}

	// Owner should be able to login successfully

	@Test
	void ownerLoginShouldWork() throws Exception {

		Staff owner = new Staff();

		owner.setFirstName("Test");
		owner.setLastName("Owner");
		owner.setEmail("test-owner@cookiegram.test");
		owner.setPassword(passwordEncoder.encode("TestOwner123!"));
		owner.setRole("OWNER");
		owner.setActive(true);

		staffRepository.save(owner);

		mockMvc.perform(formLogin().user("test-owner@cookiegram.test").password("TestOwner123!"))
				.andExpect(authenticated().withRoles("OWNER")).andExpect(redirectedUrl("/owner"));
	}

	// Wrong password should not allow login
	@Test
	void invalidLoginShouldFail() throws Exception {

		mockMvc.perform(formLogin().user("customer@cookiegram.com").password("wrongPassword"))
				.andExpect(unauthenticated()).andExpect(redirectedUrl("/login?error"));
	}

	// Customer must not be able to enter the Owner area
	@Test
	void customerShouldNotAccessOwnerPage() throws Exception {

		var customer = TestFixtures.customer(customerRepository, passwordEncoder);
		mockMvc.perform(get("/owner").session(TestFixtures.login(mockMvc, customer.getEmail(), "CUSTOMER")))
				.andExpect(status().isForbidden());
	}

	// Owner should be able to access the Owner dashboard
	@Test
	void ownerShouldAccessOwnerPage() throws Exception {

		var owner = TestFixtures.staff(staffRepository, passwordEncoder, "OWNER");
		mockMvc.perform(get("/owner").session(TestFixtures.login(mockMvc, owner.getEmail(), "OWNER"))).andExpect(status().isOk());
	}

    @Test
    void customerSessionShouldExpireAfterPasswordChange() throws Exception {
        var customer = TestFixtures.customer(customerRepository, passwordEncoder);
        var session = TestFixtures.login(mockMvc, customer.getEmail(), "CUSTOMER");
        mockMvc.perform(get("/customer").session(session)).andExpect(status().isOk());

        customer.setPassword(passwordEncoder.encode("DifferentPassword123!"));
        customerRepository.saveAndFlush(customer);
        mockMvc.perform(get("/customer").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?sessionExpired"));
    }

	// Guest should be able to access the cookie ordering flow
	@Test
	void guestShouldAccessCookieDetails() throws Exception {

		mockMvc.perform(get("/cookie-details")).andExpect(status().isOk());
	}

	// Guest should be able to access the cart
	@Test
	void guestShouldAccessCart() throws Exception {

		mockMvc.perform(get("/cart")).andExpect(status().isOk());
	}
}