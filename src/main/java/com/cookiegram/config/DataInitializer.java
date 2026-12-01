package com.cookiegram.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import com.cookiegram.model.Customer;
import com.cookiegram.model.Staff;
import com.cookiegram.repository.CustomerRepository;
import com.cookiegram.repository.StaffRepository;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

	private final CustomerRepository customerRepository;
	private final PasswordEncoder passwordEncoder;
	private final StaffRepository staffRepository;

	@Override
	public void run(String... args) throws Exception {

		// Create Owner account
		createStaff(System.getenv("COOKIEGRAM_OWNER_EMAIL"), System.getenv("COOKIEGRAM_OWNER_PASSWORD"), "Owner",
				"Account", "OWNER");

		// Create Baker account
		createStaff(System.getenv("COOKIEGRAM_BAKER_EMAIL"), System.getenv("COOKIEGRAM_BAKER_PASSWORD"), "Baker",
				"Account", "BAKER");

		String customerEmail = System.getenv("COOKIEGRAM_CUSTOMER_EMAIL");

		String customerPassword = System.getenv("COOKIEGRAM_CUSTOMER_PASSWORD");

		if (customerEmail != null && !customerEmail.isBlank() && customerPassword != null && !customerPassword.isBlank()
				&& !customerRepository.existsByEmailIgnoreCase(customerEmail)) {

			Customer customer = new Customer();

			customer.setFirstName("Demo");
			customer.setLastName("Customer");
			customer.setEmail(customerEmail.trim().toLowerCase());
			customer.setPassword(passwordEncoder.encode(customerPassword));

			customerRepository.save(customer);
		}
	}

	private void createStaff(String email, String password, String firstName, String lastName, String role) {

		if (email == null || email.isBlank() || password == null || password.isBlank()) {
			return;
		}

		if (!staffRepository.existsByEmailIgnoreCase(email)) {

			Staff staff = new Staff();

			staff.setFirstName(firstName);
			staff.setLastName(lastName);
			staff.setEmail(email.trim().toLowerCase());
			staff.setPassword(passwordEncoder.encode(password));
			staff.setRole(role);
			staff.setActive(true);

			staffRepository.save(staff);
		}
	}
}
