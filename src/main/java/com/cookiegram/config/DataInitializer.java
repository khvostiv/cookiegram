package com.cookiegram.config;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.transaction.annotation.Transactional;
import com.cookiegram.model.BusinessSettings;
import com.cookiegram.model.BusinessHours;
import com.cookiegram.model.Product;
import com.cookiegram.repository.BusinessSettingsRepository;
import com.cookiegram.repository.BusinessHoursRepository;
import com.cookiegram.repository.ProductRepository;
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
	private final BusinessSettingsRepository settingsRepository;
	private final BusinessHoursRepository hoursRepository;
	private final ProductRepository productRepository;

	@Value("${app.bootstrap.open-for-orders:true}")
	private boolean openForOrders;

	@Override
	@Transactional
	public void run(String... args) throws Exception {
		initializeBusinessData();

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

	// Initialize missing records without overwriting existing business data.
	private void initializeBusinessData() {
		long settingsCount = settingsRepository.count();
		if (settingsCount > 1) {
			throw new IllegalStateException("Multiple business settings records exist. Review them before starting CookieGram.");
		}
		if (settingsCount == 0) {
			BusinessSettings settings = new BusinessSettings();
			settings.setDeliveryFee(new BigDecimal("10.00"));
			settings.setHstRate(new BigDecimal("0.1300"));
			settings.setAcceptingOrders(openForOrders);
			if (!openForOrders) {
				settings.setClosureMessage("Online ordering is not available yet.");
			}
			settingsRepository.save(settings);
		}

		// A new database receives standard hours; missing days in an existing schedule stay closed.
		boolean newSchedule = hoursRepository.count() == 0;
		for (DayOfWeek day : DayOfWeek.values()) {
			if (hoursRepository.findByDayOfWeek(day).isEmpty()) {
				hoursRepository.save(newSchedule
						? new BusinessHours(day, LocalTime.of(9, 0), LocalTime.of(18, 0), false)
						: new BusinessHours(day, null, null, true));
			}
		}

		// Never recreate a product that the owner deliberately archived.
		if (productRepository.count() == 0) {
			Product product = new Product(null, "Chocolate Chip Cookie Pizza",
					"Pizza-sized chocolate chip cookie with a personalized icing message.",
					new BigDecimal("24.99"), openForOrders);
			product.setAltText("Chocolate Chip Cookie Pizza");
			if (!openForOrders) {
				product.setAvailabilityReason("Configure inventory and product availability before accepting orders.");
			}
			productRepository.save(product);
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
