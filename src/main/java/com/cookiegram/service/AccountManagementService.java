package com.cookiegram.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.cookiegram.model.Staff;
import com.cookiegram.model.Customer;
import com.cookiegram.repository.StaffRepository;
import com.cookiegram.repository.CustomerRepository;

/**
 * Manages staff records and authenticated account settings.
 */
@Service
public class AccountManagementService {
	private final StaffRepository staff;
	private final CustomerRepository customers;
	private final PasswordEncoder encoder;
	private final com.cookiegram.repository.CustomerInquiryRepository inquiries;
	private static final Set<String> ROLES = Set.of("BAKER", "ORDER_TAKING", "DELIVERY", "ADMIN");

	public AccountManagementService(StaffRepository staff, CustomerRepository customers, PasswordEncoder encoder,
			com.cookiegram.repository.CustomerInquiryRepository inquiries) {
		this.staff = staff;
		this.customers = customers;
		this.encoder = encoder;
		this.inquiries = inquiries;
	}

	/** Restricted view; credentials are never returned. */
	public record StaffView(Long id, String firstName, String lastName, String email, String phone,
			LocalDate employmentStartDate, String notes, String role, boolean active) {
	}

	public record StaffInput(String firstName, String lastName, String email, String phone,
			LocalDate employmentStartDate, String notes, String role, String password) {
	}

	public record AccountView(Long id, String firstName, String lastName, String email, String role) {
	}

	public record ProfileInput(String firstName, String lastName) {
	}

	public record PasswordInput(String currentPassword, String newPassword) {
	}

	/**
	 * Returns the current staff records, optionally filtered by role, status and
	 * search.
	 */
	@Transactional(readOnly = true)
	public List<StaffView> list(String search, String role, Boolean active) {
		String q = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
		return staff.findAll().stream()
				.filter(s -> role == null || role.isBlank() || role.equalsIgnoreCase(s.getRole()))
				.filter(s -> active == null || active == s.isActive())
				.filter(s -> (s.getFirstName() + " " + s.getLastName() + " " + s.getEmail()).toLowerCase(Locale.ROOT)
						.contains(q))
				.map(this::view).toList();
	}

	/** Retrieves a restricted staff view. */
	@Transactional(readOnly = true)
	public StaffView get(Long id) {
		return view(find(id));
	}

	/** Creates a staff login with an encoded temporary password. */
	@Transactional
	public StaffView add(StaffInput input) {
		String email = required(input.email(), "Email", 254).toLowerCase(Locale.ROOT);
		if (!email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))
			throw new IllegalArgumentException("Invalid email.");
		if (staff.existsByEmailIgnoreCase(email) || customers.existsByEmailIgnoreCase(email))
			throw new IllegalArgumentException("Email already exists.");
		Staff s = new Staff();
		s.setEmail(email);
		s.setPassword(encoder.encode(password(input.password())));
		apply(s, input);
		s.setActive(true);
		return view(staff.save(s));
	}

	/**
	 * Updates staff information; login email changes need separate verification.
	 */
	@Transactional
	public StaffView update(Long id, StaffInput input) {
		Staff s = manageable(id);
		if (input.email() != null && !s.getEmail().equalsIgnoreCase(input.email().trim()))
			throw new IllegalArgumentException("Login email changes require separate verification.");
		if (input.password() != null && !input.password().isBlank())
			throw new IllegalArgumentException("Use the dedicated password operation.");
		apply(s, input);
		return view(staff.save(s));
	}

	/** Changes staff access without deleting historical identity records. */
	@Transactional
	public StaffView activation(Long id, boolean active) {
		Staff s = manageable(id);
		if (!active && inquiries.existsByAssignedStaffIdAndStatusNot(id, "Resolved"))
			throw new IllegalArgumentException("Reassign unresolved inquiries before deactivating staff.");
		s.setActive(active);
		return view(staff.save(s));
	}

	/** Reads the authenticated owner's own account. */
	@Transactional(readOnly = true)
	public AccountView ownerAccount(String email) {
		return account(owner(email));
	}

	/** Updates the owner's name without changing login identity or permissions. */
	@Transactional
	public AccountView ownerProfile(String email, ProfileInput input) {
		Staff s = owner(email);
		s.setFirstName(required(input.firstName(), "First name", 100));
		s.setLastName(required(input.lastName(), "Last name", 100));
		return account(staff.save(s));
	}

	/** Changes the owner's password after verifying the current password. */
	@Transactional
	public void ownerPassword(String email, PasswordInput input) {
		Staff s = owner(email);
		verify(input, s.getPassword());
		s.setPassword(encoder.encode(password(input.newPassword())));
		staff.save(s);
	}

	/** Reads the authenticated customer's own account. */
	@Transactional(readOnly = true)
	public AccountView customerAccount(String email) {
		return account(customer(email));
	}

	/** Updates the authenticated customer's name. */
	@Transactional
	public AccountView customerProfile(String email, ProfileInput input) {
		Customer c = customer(email);
		c.setFirstName(required(input.firstName(), "First name", 100));
		c.setLastName(required(input.lastName(), "Last name", 100));
		return account(customers.save(c));
	}

	/** Changes the customer's password after verifying the current password. */
	@Transactional
	public void customerPassword(String email, PasswordInput input) {
		Customer c = customer(email);
		verify(input, c.getPassword());
		c.setPassword(encoder.encode(password(input.newPassword())));
		customers.save(c);
	}

	private void apply(Staff s, StaffInput i) {
		String role = required(i.role(), "Role", 30).toUpperCase(Locale.ROOT);
		if (!ROLES.contains(role))
			throw new IllegalArgumentException("Unsupported staff role.");
		s.setFirstName(required(i.firstName(), "First name", 100));
		s.setLastName(required(i.lastName(), "Last name", 100));
		s.setRole(role);
		s.setPhone(optional(i.phone(), 30));
		s.setEmploymentStartDate(i.employmentStartDate());
		s.setNotes(optional(i.notes(), 2000));
	}

	private Staff find(Long id) {
		return staff.findById(id).orElseThrow(() -> new IllegalArgumentException("Staff not found."));
	}

	private Staff manageable(Long id) {
		Staff s = find(id);
		if ("OWNER".equalsIgnoreCase(s.getRole()))
			throw new IllegalArgumentException("Owner accounts cannot be managed here.");
		return s;
	}

	private Staff owner(String email) {
		Staff s = staff.findByEmailIgnoreCase(email).orElseThrow(() -> new SecurityException("Account unavailable."));
		if (!s.isActive() || !"OWNER".equalsIgnoreCase(s.getRole()))
			throw new SecurityException("Account unavailable.");
		return s;
	}

	private Customer customer(String email) {
		return customers.findByEmailIgnoreCase(email).orElseThrow(() -> new SecurityException("Account unavailable."));
	}

	private void verify(PasswordInput i, String encoded) {
		if (i.currentPassword() == null || !encoder.matches(i.currentPassword(), encoded))
			throw new IllegalArgumentException("Current password is incorrect.");
	}

	private String password(String value) {
		if (value == null || value.length() < 12 || value.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
			throw new IllegalArgumentException("Password must be at least 12 characters and at most 72 UTF-8 bytes.");
		return value;
	}

	private static String required(String v, String label, int max) {
		if (v == null || v.isBlank() || v.trim().length() > max)
			throw new IllegalArgumentException(label + " is required and must not exceed " + max + " characters.");
		return v.trim();
	}

	private static String optional(String v, int max) {
		if (v != null && v.length() > max)
			throw new IllegalArgumentException("Field exceeds maximum length.");
		return v == null ? null : v.trim();
	}

	private StaffView view(Staff s) {
		return new StaffView(s.getId(), s.getFirstName(), s.getLastName(), s.getEmail(), s.getPhone(),
				s.getEmploymentStartDate(), s.getNotes(), s.getRole(), s.isActive());
	}

	private AccountView account(Staff s) {
		return new AccountView(s.getId(), s.getFirstName(), s.getLastName(), s.getEmail(), s.getRole());
	}

	private AccountView account(Customer c) {
		return new AccountView(c.getId(), c.getFirstName(), c.getLastName(), c.getEmail(), "CUSTOMER");
	}
}
