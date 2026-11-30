package com.cookiegram.config;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.cookiegram.model.Customer;
import com.cookiegram.model.Order;
import com.cookiegram.model.Staff;
import com.cookiegram.repository.CustomerRepository;
import com.cookiegram.repository.OrderRepository;
import com.cookiegram.repository.StaffRepository;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

	private final OrderRepository orderRepository;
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

		String customerEmail =
		        System.getenv("COOKIEGRAM_CUSTOMER_EMAIL");

		String customerPassword =
		        System.getenv("COOKIEGRAM_CUSTOMER_PASSWORD");

		if (customerEmail != null
		        && !customerEmail.isBlank()
		        && customerPassword != null
		        && !customerPassword.isBlank()
		        && !customerRepository.existsByEmailIgnoreCase(customerEmail)) {

		    Customer customer = new Customer();

		    customer.setFirstName("Demo");
		    customer.setLastName("Customer");
		    customer.setEmail(
		        customerEmail.trim().toLowerCase()
		    );
		    customer.setPassword(
		        passwordEncoder.encode(customerPassword)
		    );

		    customerRepository.save(customer);
		}

		// Only add demo orders if the database is empty
		if (orderRepository.count() == 0) {

			Order order1 = new Order();

			order1.setOrderNumber("CG-1000");
			order1.setProductName("Chocolate Chip Cookie Pizza");
			order1.setIcingColor("Pink");
			order1.setCookieMessage("Happy Birthday!");
			order1.setQuantity(1);
			order1.setOrderMethod("Pickup");
			order1.setRequiredDate(LocalDate.now());
			order1.setRequiredTime("2:00 PM");
			order1.setFirstName("Sarah");
			order1.setLastName("Smith");
			order1.setEmail("sarah@email.com");
			order1.setPhone("416-555-1000");
			order1.setStatus("Pending");
			order1.setUnitPrice(new BigDecimal("24.99"));
			order1.setDeliveryFee(new BigDecimal("0.00"));

			orderRepository.save(order1);

			Order order2 = new Order();

			order2.setOrderNumber("CG-1001");
			order2.setProductName("Chocolate Chip Cookie Pizza");
			order2.setIcingColor("Blue");
			order2.setCookieMessage("Congratulations!");
			order2.setQuantity(2);
			order2.setOrderMethod("Delivery");
			order2.setRequiredDate(LocalDate.now());
			order2.setRequiredTime("4:00 PM");
			order2.setFirstName("John");
			order2.setLastName("Patel");
			order2.setEmail("john@email.com");
			order2.setPhone("647-555-1001");
			order2.setStatus("Preparing");
			order2.setUnitPrice(new BigDecimal("24.99"));
			order2.setDeliveryFee(new BigDecimal("10.00"));

			orderRepository.save(order2);

			Order order3 = new Order();

			order3.setOrderNumber("CG-1002");
			order3.setProductName("Chocolate Chip Cookie Pizza");
			order3.setIcingColor("Red");
			order3.setCookieMessage("Happy Anniversary!");
			order3.setQuantity(1);
			order3.setOrderMethod("Pickup");
			order3.setRequiredDate(LocalDate.now());
			order3.setRequiredTime("5:00 PM");
			order3.setFirstName("Emily");
			order3.setLastName("Brown");
			order3.setEmail("emily@email.com");
			order3.setPhone("905-555-1002");
			order3.setStatus("Ready");
			order3.setUnitPrice(new BigDecimal("24.99"));
			order3.setDeliveryFee(new BigDecimal("0.00"));

			orderRepository.save(order3);

			Order order4 = new Order();

			order4.setOrderNumber("CG-1003");
			order4.setProductName("Chocolate Chip Cookie Pizza");
			order4.setIcingColor("Green");
			order4.setCookieMessage("Best Wishes!");
			order4.setQuantity(2);
			order4.setOrderMethod("Delivery");
			order4.setRequiredDate(LocalDate.now().plusDays(1));
			order4.setRequiredTime("1:00 PM");
			order4.setFirstName("Michael");
			order4.setLastName("Lee");
			order4.setEmail("michael@email.com");
			order4.setPhone("289-555-1003");
			order4.setStatus("Pending");
			order4.setUnitPrice(new BigDecimal("24.99"));
			order4.setDeliveryFee(new BigDecimal("10.00"));

			orderRepository.save(order4);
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