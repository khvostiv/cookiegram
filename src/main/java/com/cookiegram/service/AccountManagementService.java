package com.cookiegram.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.nio.charset.StandardCharsets;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cookiegram.model.Staff;
import com.cookiegram.model.Customer;
import com.cookiegram.repository.StaffRepository;
import com.cookiegram.repository.CustomerRepository;
import com.cookiegram.repository.CustomerInquiryRepository;

import com.cookiegram.repository.OrderRepository;
import java.time.Instant;
import java.security.SecureRandom;

import jakarta.servlet.http.HttpSession;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Manages staff accounts and authenticated account settings.
 *
 * Supports individual permissions, account activation,
 * assignment checks and secure password management.
 *
 */
@Service
public class AccountManagementService {

    private final StaffRepository staff;
    private final CustomerRepository customers;
    private final PasswordEncoder encoder;
    private final CustomerInquiryRepository inquiries;
    private final OrderRepository orders;

    private static final Set<String> ROLES = Set.of("BAKER", "ORDER_TAKING","DELIVERY", "ADMIN");
    
    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${app.mail.from:}")
    private String mailFrom;

    private static final SecureRandom EMAIL_RANDOM =
            new SecureRandom();

    private static final String EMAIL_CHANGE_KEY =
            "cookiegram.owner.email.change";

    /**
     * Constructs the account management service.
     *
     * @param staff staff repository
     * @param customers customer repository
     * @param encoder password encoder
     * @param inquiries customer inquiry repository
     */
    public AccountManagementService(
            StaffRepository staff,
            CustomerRepository customers,
            PasswordEncoder encoder,
            CustomerInquiryRepository inquiries,
            OrderRepository orders) {

        this.staff = staff;
        this.customers = customers;
        this.encoder = encoder;
        this.inquiries = inquiries;
        this.orders = orders;
    }

    /**
     * Represents staff information without exposing credentials.
     */
    public record StaffView(
            Long id,
            String firstName,
            String lastName,
            String email,
            String phone,
            LocalDate employmentStartDate,
            String notes,
            String role,
            boolean active,
            Set<String> permissions,
            long activeAssignmentCount) {
    }

    /**
     * Represents submitted staff account information.
     */
    public record StaffInput(
            String firstName,
            String lastName,
            String email,
            String phone,
            LocalDate employmentStartDate,
            String notes,
            String role,
            String password,
            Set<String> permissions) {
    }

    /**
     * Represents authenticated account information without
     * exposing passwords or other authentication secrets.
     */
    public record AccountView(
            Long id,
            String firstName,
            String lastName,
            String email,
            String role,
            String phone,
            boolean active) {

        public AccountView(
                Long id,
                String firstName,
                String lastName,
                String email,
                String role) {

            this(id, firstName, lastName,
                    email, role, null, true);
        }
    }

    /**
     * Represents a personal account profile update.
     */
    public record ProfileInput(
            String firstName,
            String lastName,
            String phone) {

        public ProfileInput(
                String firstName,
                String lastName) {

            this(firstName, lastName, null);
        }
    }

    /**
     * Represents a password change.
     */
    public record PasswordInput(
            String currentPassword,
            String newPassword) {
    }

    /**
     * Retrieves staff accounts using optional filters.
     *
     * @param search optional search keyword
     * @param role optional staff role
     * @param active optional activation status
     * @return matching staff accounts
     */
    @Transactional(readOnly = true)
    public List<StaffView> list(
            String search, String role, Boolean active) {

        String q = search == null
                ? ""
                : search.trim().toLowerCase(Locale.ROOT);

        return staff.findAll().stream()
                .filter(s ->
                    role == null || role.isBlank()
                    || role.equalsIgnoreCase(s.getRole()))
                .filter(s ->
                    active == null || active == s.isActive())
                .filter(s ->
                    (s.getFirstName() + " "
                    + s.getLastName() + " "
                    + s.getEmail())
                    .toLowerCase(Locale.ROOT)
                    .contains(q))
                .map(this::view)
                .toList();
    }

    /**
     * Retrieves an individual staff account.
     *
     * @param id staff identifier
     * @return staff information
     */
    @Transactional(readOnly = true)
    public StaffView get(Long id) {

        return view(find(id));
    }

    /**
     * Creates a staff account with an encoded password.
     *
     * @param input submitted staff information
     * @return created staff account
     */
    @Transactional
    public StaffView add(StaffInput input) {

        String email =
                required(input.email(), "Email", 254)
                .toLowerCase(Locale.ROOT);

        if (!email.matches(
                "[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {

            throw new IllegalArgumentException(
                    "Invalid email.");
        }

        if (staff.existsByEmailIgnoreCase(email)
                || customers.existsByEmailIgnoreCase(email)) {

            throw new IllegalArgumentException(
                    "Email already exists.");
        }

        Staff s = new Staff();

        s.setEmail(email);
        s.setPassword(
                encoder.encode(
                    staffPassword(input.password())));

        apply(s, input);

        s.setActive(true);

        return view(staff.save(s));
    }

    /**
     * Updates staff account information and permissions.
     * Protects existing active staff assignments.
     *
     * @param id staff identifier
     * @param input updated staff information
     * @return updated staff account
     */
    @Transactional
    public StaffView update(Long id, StaffInput input) {

        Staff s = manageable(id);

        if (input.email() != null
                && !s.getEmail().equalsIgnoreCase(
                    input.email().trim())) {

            throw new IllegalArgumentException(
                    "Login email changes require separate verification.");
        }

        if (input.password() != null
                && !input.password().isBlank()) {

            throw new IllegalArgumentException(
                    "Use the dedicated password operation.");
        }

        String previousRole = s.getRole();

        Set<String> previousPermissions =
                Set.copyOf(s.getEffectivePermissions());

        apply(s, input);

        boolean roleChanged =
                !previousRole.equalsIgnoreCase(s.getRole());

        boolean permissionsRemoved =
                !s.getEffectivePermissions()
                        .containsAll(previousPermissions);

        if ((roleChanged || permissionsRemoved)
                && activeAssignments(id) > 0) {

            throw new IllegalArgumentException(
                    "Reassign active orders and unresolved inquiries "
                    + "before changing roles or removing permissions.");
        }

        return view(staff.save(s));
    }

    /**
     * Activates or deactivates a staff account.
     * Prevents deactivation while active assignments exist.
     *
     * @param id staff identifier
     * @param active requested activation status
     * @return updated staff account
     */
    @Transactional
    public StaffView activation(Long id, boolean active) {

        Staff s = manageable(id);

        if (!active && activeAssignments(id) > 0) {

            throw new IllegalArgumentException(
                    "Reassign active orders and unresolved "
                    + "inquiries before deactivating staff.");
        }

        s.setActive(active);

        return view(staff.save(s));
    }

    /**
     * Retrieves the authenticated owner's account.
     *
     * @param email authenticated login email
     * @return owner account information
     */
    @Transactional(readOnly = true)
    public AccountView ownerAccount(String email) {

        return account(owner(email));
    }

    /**
     * Updates the authenticated owner's name.
     *
     * @param email authenticated login email
     * @param input updated profile information
     * @return updated owner account
     */
    @Transactional
    public AccountView ownerProfile(
            String email, ProfileInput input) {

        Staff s = owner(email);

        s.setFirstName(
                required(input.firstName(), "First name", 100));

        s.setLastName(
                required(input.lastName(), "Last name", 100));
        
        if (input.phone() != null) {

            String phone = input.phone().trim();

            if (!phone.isEmpty()
                    && !phone.matches("[+0-9() .-]{7,30}")) {

                throw new IllegalArgumentException(
                        "Invalid private phone number.");
            }

            s.setPhone(phone.isEmpty() ? null : phone);
        }

        return account(staff.save(s));
    }

    /**
     * Updates the owner's password after verification.
     *
     * @param email authenticated login email
     * @param input current and new password
     */
    @Transactional
    public void ownerPassword(
            String email, PasswordInput input) {

        Staff s = owner(email);

        verify(input, s.getPassword());

        s.setPassword(
                encoder.encode(
                    password(input.newPassword())));

        staff.save(s);
    }

    /**
     * Retrieves an authenticated customer account.
     *
     * @param email authenticated login email
     * @return customer account information
     */
    @Transactional(readOnly = true)
    public AccountView customerAccount(String email) {

        return account(customer(email));
    }

    /**
     * Updates authenticated customer profile information.
     *
     * @param email authenticated login email
     * @param input updated profile
     * @return updated customer account
     */
    @Transactional
    public AccountView customerProfile(
            String email, ProfileInput input) {

        Customer c = customer(email);

        c.setFirstName(
                required(input.firstName(), "First name", 100));

        c.setLastName(
                required(input.lastName(), "Last name", 100));

        return account(customers.save(c));
    }

    /**
     * Updates the authenticated customer's password.
     *
     * @param email authenticated login email
     * @param input current and new password
     */
    @Transactional
    public void customerPassword(
            String email, PasswordInput input) {

        Customer c = customer(email);

        verify(input, c.getPassword());

        c.setPassword(
                encoder.encode(
                    password(input.newPassword())));

        customers.save(c);
    }

    /**
     * Applies validated staff information and permissions.
     *
     * @param s staff account
     * @param i submitted account information
     */
    private void apply(Staff s, StaffInput i) {

        String role =
                required(i.role(), "Role", 30)
                .toUpperCase(Locale.ROOT);

        if (!ROLES.contains(role)) {

            throw new IllegalArgumentException(
                    "Unsupported staff role.");
        }

        s.setFirstName(
                required(i.firstName(), "First name", 100));

        s.setLastName(
                required(i.lastName(), "Last name", 100));

        s.setRole(role);
        s.setPhone(optional(i.phone(), 30));
        s.setEmploymentStartDate(i.employmentStartDate());
        s.setNotes(optional(i.notes(), 2000));

        if (i.permissions() != null) {

            if (!Staff.SUPPORTED_PERMISSIONS.containsAll(
                    i.permissions())) {

                throw new IllegalArgumentException(
                        "Unsupported staff permission.");
            }

            String permissions = i.permissions()
                    .stream()
                    .sorted()
                    .collect(
                        java.util.stream.Collectors.joining(","));

            s.setPermissionCodes(permissions);
        }
    }

    /**
     * Counts unresolved inquiries and active order
     * assignments belonging to a staff member.
     *
     * @param id staff identifier
     * @return total active assignment count
     */
    private long activeAssignments(Long id) {

        if (id == null) {
            return 0;
        }

        long inquiryCount = inquiries
                .findByAssignedStaffIdOrderByIdDesc(id)
                .stream()
                .filter(inquiry ->
                    !"Resolved".equalsIgnoreCase(
                        inquiry.getStatus()))
                .count();

        long orderCount = orders.countActiveAssignedOrders(id);

        return inquiryCount + orderCount;
    }

    /**
     * Finds an existing staff account.
     *
     * @param id staff identifier
     * @return matching staff account
     */
    private Staff find(Long id) {

        return staff.findById(id)
                .orElseThrow(() ->
                    new IllegalArgumentException(
                        "Staff not found."));
    }

    /**
     * Retrieves and locks a manageable staff account
     * during account updates.
     *
     * Protects owner accounts and prevents concurrent
     * staff assignment conflicts.
     *
     * @param id staff identifier
     * @return manageable staff account
     */
    private Staff manageable(Long id) {

        Staff s = staff.findByIdForUpdate(id)
                .orElseThrow(() ->
                    new IllegalArgumentException(
                        "Staff not found."));

        if ("OWNER".equalsIgnoreCase(s.getRole())) {

            throw new IllegalArgumentException(
                    "Owner accounts cannot be managed here.");
        }

        return s;
    }
    /**
     * Retrieves an active authenticated owner.
     *
     * @param email login email
     * @return owner account
     */
    private Staff owner(String email) {

        Staff s = staff.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                    new SecurityException(
                        "Account unavailable."));

        if (!s.isActive()
                || !"OWNER".equalsIgnoreCase(s.getRole())) {

            throw new SecurityException(
                    "Account unavailable.");
        }

        return s;
    }

    /**
     * Retrieves an authenticated customer.
     *
     * @param email login email
     * @return customer account
     */
    private Customer customer(String email) {

        return customers.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                    new SecurityException(
                        "Account unavailable."));
    }

    /**
     * Verifies the current account password.
     *
     * @param i password change request
     * @param encoded currently encoded password
     */
    private void verify(PasswordInput i, String encoded) {

        if (i.currentPassword() == null
                || !encoder.matches(
                    i.currentPassword(), encoded)) {

            throw new IllegalArgumentException(
                    "Current password is incorrect.");
        }
    }

    /**
     * Validates temporary staff passwords.
     *
     * @param value submitted password
     * @return validated password
     */
    private String staffPassword(String value) {

        if (value == null || value.length() < 6
                || value.isBlank()
                || value.getBytes(
                    StandardCharsets.UTF_8).length > 72) {

            throw new IllegalArgumentException(
                    "Staff password must be at least "
                    + "6 characters and at most 72 UTF-8 bytes.");
        }

        return value;
    }

    /**
     * Validates owner and customer password changes.
     *
     * @param value submitted password
     * @return validated password
     */
    private String password(String value) {

        if (value == null || value.length() < 12
                || value.isBlank()
                || value.getBytes(
                    StandardCharsets.UTF_8).length > 72) {

            throw new IllegalArgumentException(
                    "Password must be at least "
                    + "12 characters and at most 72 UTF-8 bytes.");
        }

        return value;
    }

    /**
     * Validates a required text field.
     *
     * @param v submitted value
     * @param label field name
     * @param max maximum character count
     * @return validated value
     */
    private static String required(
            String v, String label, int max) {

        if (v == null || v.isBlank()
                || v.trim().length() > max) {

            throw new IllegalArgumentException(
                    label + " is required and must not exceed "
                    + max + " characters.");
        }

        return v.trim();
    }

    /**
     * Validates optional text.
     *
     * @param v submitted value
     * @param max maximum character count
     * @return validated value
     */
    private static String optional(String v, int max) {

        if (v != null && v.length() > max) {

            throw new IllegalArgumentException(
                    "Field exceeds maximum length.");
        }

        return v == null ? null : v.trim();
    }

    /**
     * Creates a restricted staff response.
     *
     * @param s staff account
     * @return staff information without credentials
     */
    private StaffView view(Staff s) {

        return new StaffView(
                s.getId(),
                s.getFirstName(),
                s.getLastName(),
                s.getEmail(),
                s.getPhone(),
                s.getEmploymentStartDate(),
                s.getNotes(),
                s.getRole(),
                s.isActive(),
                s.getEffectivePermissions(),
                activeAssignments(s.getId()));
    }

    /**
     * Creates a restricted owner account response.
     *
     * @param s authenticated owner account
     * @return personal account information
     */
    private AccountView account(Staff s) {

        return new AccountView(
                s.getId(),
                s.getFirstName(),
                s.getLastName(),
                s.getEmail(),
                s.getRole(),
                s.getPhone(),
                s.isActive());
    }

    /**
     * Creates a customer account response.
     *
     * @param c customer account
     * @return account information
     */
    private AccountView account(Customer c) {

        return new AccountView(
                c.getId(),
                c.getFirstName(),
                c.getLastName(),
                c.getEmail(),
                "CUSTOMER");
    }
    
    /**
     * Represents a verified login email change request.
     */
    public record EmailChangeInput(
            String newEmail,
            String currentPassword) {
    }

    /**
     * Represents confirmation codes sent to both addresses.
     */
    public record EmailConfirmationInput(
            String oldCode,
            String newCode) {
    }

    /**
     * Stores temporary hashed verification codes in the
     * authenticated server-side HTTP session.
     */
    private record PendingEmailChange(
            Long staffId,
            String oldEmail,
            String newEmail,
            String oldHash,
            String newHash,
            Instant expiresAt,
            int attempts) {
    }

    /**
     * Starts an owner login email change after verifying
     * the current password.
     *
     * Sends separate verification codes to the old and
     * new email addresses.
     *
     * @param email authenticated login email
     * @param input email change request
     * @param session authenticated HTTP session
     */
    @Transactional(readOnly = true)
    public void startOwnerEmailChange(
            String email,
            EmailChangeInput input,
            HttpSession session) {

        Staff s = owner(email);

        if (input.currentPassword() == null
                || !encoder.matches(
                    input.currentPassword(),
                    s.getPassword())) {

            throw new IllegalArgumentException(
                    "Current password is incorrect.");
        }

        String newEmail = required(
                input.newEmail(), "Email", 254)
                .toLowerCase(Locale.ROOT);

        if (!newEmail.matches(
                "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {

            throw new IllegalArgumentException(
                    "Invalid email address.");
        }

        if (staff.existsByEmailIgnoreCase(newEmail)
                || customers.existsByEmailIgnoreCase(newEmail)) {

            throw new IllegalArgumentException(
                    "Email is already in use.");
        }

        if (mailSender == null || mailFrom == null
                || mailFrom.isBlank()) {

            throw new IllegalStateException(
                    "Email verification service is not configured.");
        }

        synchronized (session) {

            Instant now = Instant.now();

            Instant lastRequest = (Instant) session.getAttribute(
                    EMAIL_CHANGE_KEY + ".last");

            if (lastRequest != null
                    && now.isBefore(lastRequest.plusSeconds(60))) {

                throw new IllegalArgumentException(
                        "Please wait before requesting another code.");
            }

            session.setAttribute(
                    EMAIL_CHANGE_KEY + ".last", now);

            session.removeAttribute(EMAIL_CHANGE_KEY);

            String oldCode = String.format(
                    "%08d",
                    EMAIL_RANDOM.nextInt(100_000_000));

            String newCode = String.format(
                    "%08d",
                    EMAIL_RANDOM.nextInt(100_000_000));

            try {

                sendVerificationCode(
                        s.getEmail(), oldCode, "current");

                sendVerificationCode(
                        newEmail, newCode, "new");

            } catch (org.springframework.mail.MailException ex) {

                throw new IllegalStateException(
                        "Unable to send verification emails.");
            }

            session.setAttribute(
                    EMAIL_CHANGE_KEY,
                    new PendingEmailChange(
                        s.getId(),
                        s.getEmail(),
                        newEmail,
                        encoder.encode(oldCode),
                        encoder.encode(newCode),
                        now.plusSeconds(600),
                        0));
        }
    }

    /**
     * Sends a verification code through the configured
     * email service.
     *
     * @param address destination email
     * @param code temporary verification code
     * @param type current or new email address
     */
    private void sendVerificationCode(
            String address,
            String code,
            String type) {

        SimpleMailMessage message =
                new SimpleMailMessage();

        message.setFrom(mailFrom);
        message.setTo(address);
        message.setSubject(
                "CookieGram account email verification");

        message.setText(
                "Your CookieGram " + type
                + " email verification code is: "
                + code
                + "\nThis code expires in 10 minutes."
                + "\nIf you did not request this change, "
                + "do not share the code.");

        mailSender.send(message);
    }

    /**
     * Confirms a login email change after both addresses
     * have been verified.
     *
     * @param email authenticated login email
     * @param input verification codes
     * @param session authenticated HTTP session
     * @return updated owner account
     */
    @Transactional
    public AccountView confirmOwnerEmailChange(
            String email,
            EmailConfirmationInput input,
            HttpSession session) {

        synchronized (session) {

            PendingEmailChange pending =
                    (PendingEmailChange)
                            session.getAttribute(EMAIL_CHANGE_KEY);

            if (pending == null
                    || Instant.now().isAfter(pending.expiresAt())
                    || pending.attempts() >= 5
                    || !pending.oldEmail().equalsIgnoreCase(email)) {

                session.removeAttribute(EMAIL_CHANGE_KEY);

                throw new IllegalArgumentException(
                        "Verification request is invalid or expired.");
            }

            session.setAttribute(
                    EMAIL_CHANGE_KEY,
                    new PendingEmailChange(
                        pending.staffId(),
                        pending.oldEmail(),
                        pending.newEmail(),
                        pending.oldHash(),
                        pending.newHash(),
                        pending.expiresAt(),
                        pending.attempts() + 1));

            if (input.oldCode() == null
                    || input.newCode() == null
                    || !input.oldCode().matches("\\d{8}")
                    || !input.newCode().matches("\\d{8}")
                    || !encoder.matches(
                        input.oldCode(), pending.oldHash())
                    || !encoder.matches(
                        input.newCode(), pending.newHash())) {

                throw new IllegalArgumentException(
                        "Incorrect verification code.");
            }

            Staff s = staff.findByIdForUpdate(
                        pending.staffId())
                    .orElseThrow(() ->
                        new SecurityException(
                            "Account unavailable."));

            if (!s.isActive()
                    || !"OWNER".equalsIgnoreCase(s.getRole())
                    || !s.getEmail().equalsIgnoreCase(email)) {

                throw new SecurityException(
                        "Account unavailable.");
            }

            if (staff.existsByEmailIgnoreCase(
                        pending.newEmail())
                    || customers.existsByEmailIgnoreCase(
                        pending.newEmail())) {

                throw new IllegalArgumentException(
                        "Email is already in use.");
            }

            s.setEmail(pending.newEmail());

            AccountView updated = account(staff.save(s));

            session.removeAttribute(EMAIL_CHANGE_KEY);

            return updated;
        }
    }
}