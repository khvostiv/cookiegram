package com.cookiegram.config;

import com.cookiegram.support.CookieGramTestData;
import org.springframework.context.annotation.Import;
import com.cookiegram.model.Staff;
import com.cookiegram.repository.StaffRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.cookiegram.model.Customer;
import com.cookiegram.repository.CustomerRepository;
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
@Import(CookieGramTestData.class)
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

		createTestOwner();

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

		mockMvc.perform(get("/owner").with(user("customer@cookiegram.com").roles("CUSTOMER")))
				.andExpect(status().isForbidden());
	}

	// Owner should be able to access the Owner dashboard
	@Test
	void ownerShouldAccessOwnerPage() throws Exception {

		Staff owner = createTestOwner();
		mockMvc.perform(get("/owner")
				.with(user(owner.getEmail()).roles("OWNER"))
				.sessionAttr(StaffAccessFilter.SESSION_STAMP, StaffAccessFilter.securityStamp(owner)))
				.andExpect(status().isOk());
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

	private Staff createTestOwner() {
		Staff owner = staffRepository.findByEmailIgnoreCase("test-owner@cookiegram.test")
				.orElseGet(Staff::new);
		owner.setFirstName("Test");
		owner.setLastName("Owner");
		owner.setEmail("test-owner@cookiegram.test");
		owner.setPassword(passwordEncoder.encode("TestOwner123!"));
		owner.setRole("OWNER");
		owner.setActive(true);
		return staffRepository.saveAndFlush(owner);
	}
}