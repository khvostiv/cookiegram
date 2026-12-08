package com.cookiegram.config;

import com.cookiegram.TestFixtures;
import com.cookiegram.model.*;
import com.cookiegram.repository.*;
import com.cookiegram.service.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:staffregression;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@Transactional
class AccountSecurityRegressionTests {
    @Autowired private MockMvc mvc;
    @Autowired private StaffRepository staff;
    @Autowired private CustomerRepository customers;
    @Autowired private PasswordEncoder encoder;
    @Autowired private CustomerPasswordResetTokenRepository tokens;
    @Autowired private CustomerPasswordResetService reset;
    @Autowired private AccountManagementService accounts;

    @Test
    void registrationStoresHashedPasswordAndNormalizesEmail() throws Exception {
        String email = UUID.randomUUID() + "@cookiegram.test";
        mvc.perform(post("/register").with(csrf()).param("firstName", "Test")
                .param("lastName", "Customer").param("email", email.toUpperCase(java.util.Locale.ROOT))
                .param("password", TestFixtures.PASSWORD).param("confirmPassword", TestFixtures.PASSWORD))
                .andExpect(redirectedUrl("/login"));
        Customer c = customers.findByEmailIgnoreCase(email).orElseThrow();
        assertEquals(email, c.getEmail());
        assertNotEquals(TestFixtures.PASSWORD, c.getPassword());
        assertTrue(encoder.matches(TestFixtures.PASSWORD, c.getPassword()));
    }

    @Test
    void registrationRejectsPasswordMismatch() throws Exception {
        String email = UUID.randomUUID() + "@cookiegram.test";
        mvc.perform(post("/register").with(csrf()).param("firstName", "Test")
                .param("lastName", "Customer").param("email", email)
                .param("password", TestFixtures.PASSWORD).param("confirmPassword", "Different password"))
                .andExpect(redirectedUrl("/register"));
        assertTrue(customers.findByEmailIgnoreCase(email).isEmpty());
    }

    @Test
    void duplicateCustomerEmailIsRejected() throws Exception {
        Customer c = TestFixtures.customer(customers, encoder);
        long before = customers.count();
        mvc.perform(post("/register").with(csrf()).param("firstName", "Duplicate")
                .param("lastName", "Customer").param("email", c.getEmail().toUpperCase(java.util.Locale.ROOT))
                .param("password", TestFixtures.PASSWORD).param("confirmPassword", TestFixtures.PASSWORD))
                .andExpect(redirectedUrl("/register"));
        assertEquals(before, customers.count());
    }

    private CustomerPasswordResetToken token(Customer customer, String raw, Instant expiration) throws Exception {
        CustomerPasswordResetToken t = new CustomerPasswordResetToken();
        t.setCustomer(customer);
        t.setTokenHash(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(raw.getBytes(StandardCharsets.US_ASCII))));
        t.setCreatedAt(Instant.now().minusSeconds(60));
        t.setExpiresAt(expiration);
        return tokens.saveAndFlush(t);
    }

    @Test
    void passwordResetConsumesTokenAndInvalidatesOtherTokensAndOldSession() throws Exception {
        Customer c = TestFixtures.customer(customers, encoder);
        var session = TestFixtures.login(mvc, c.getEmail(), "CUSTOMER");
        String raw = "A".repeat(43);
        var first = token(c, raw, Instant.now().plusSeconds(600));
        var second = token(c, "B".repeat(43), Instant.now().plusSeconds(600));
        assertTrue(reset.isValidToken(raw));
        reset.resetPassword(raw, "NewCustomerPassword123!");
        assertFalse(reset.isValidToken(raw));
        assertTrue(tokens.findById(first.getId()).orElseThrow().isUsed());
        assertTrue(tokens.findById(second.getId()).orElseThrow().isUsed());
        assertTrue(encoder.matches("NewCustomerPassword123!", c.getPassword()));
        mvc.perform(get("/customer").session(session)).andExpect(redirectedUrl("/login?sessionExpired"));
        assertThrows(IllegalArgumentException.class, () -> reset.resetPassword(raw, "AnotherPassword123!"));
    }

    @Test
    void expiredResetTokenCannotBeUsed() throws Exception {
        Customer c = TestFixtures.customer(customers, encoder);
        String raw = "C".repeat(43);
        token(c, raw, Instant.now().minusSeconds(1));
        assertFalse(reset.isValidToken(raw));
        assertThrows(IllegalArgumentException.class, () -> reset.resetPassword(raw, "NewCustomerPassword123!"));
    }

    @Test
    void unknownEmailResetRequestHasNeutralResponse() throws Exception {
        mvc.perform(post("/forgot-password").with(csrf()).param("email", "unknown-" + UUID.randomUUID() + "@cookiegram.test"))
                .andExpect(redirectedUrl("/forgot-password?requested"));
    }

    @Test
    void ownerPasswordResetInvalidatesExistingStaffSession() throws Exception {
        Staff owner = TestFixtures.staff(staff, encoder, "OWNER");
        Staff baker = TestFixtures.staff(staff, encoder, "BAKER");
        var session = TestFixtures.login(mvc, baker.getEmail(), "BAKER");
        mvc.perform(get("/baker").session(session)).andExpect(status().isOk());
        accounts.resetStaffPassword(owner.getEmail(), baker.getId(),
                new AccountManagementService.PasswordInput(TestFixtures.PASSWORD, "NewBakerPassword123!"));
        mvc.perform(get("/baker").session(session)).andExpect(status().isForbidden());
        assertTrue(encoder.matches("NewBakerPassword123!", staff.findById(baker.getId()).orElseThrow().getPassword()));
        mvc.perform(formLogin().user(baker.getEmail()).password(TestFixtures.PASSWORD)).andExpect(unauthenticated());
    }

    @Test
    void inactiveStaffCannotLogIn() throws Exception {
        Staff member = TestFixtures.staff(staff, encoder, "ORDER_TAKING");
        accounts.activation(member.getId(), false);
        mvc.perform(formLogin().user(member.getEmail()).password(TestFixtures.PASSWORD)).andExpect(unauthenticated());
    }

    @Test
    void ownerAccountCannotBeResetThroughStaffManagement() {
        Staff owner = TestFixtures.staff(staff, encoder, "OWNER");
        assertThrows(IllegalArgumentException.class, () -> accounts.resetStaffPassword(owner.getEmail(), owner.getId(),
                new AccountManagementService.PasswordInput(TestFixtures.PASSWORD, "NewOwnerPassword123!")));
    }

    @Test
    void customerCannotAccessStaffAndFinancialPages() throws Exception {
        Customer c = TestFixtures.customer(customers, encoder);
        var session = TestFixtures.login(mvc, c.getEmail(), "CUSTOMER");
        for (String path : new String[]{"/owner/staff", "/owner/api/payments", "/owner/api/inventory", "/delivery", "/order-taking"}) {
            mvc.perform(get(path).session(session)).andExpect(status().isForbidden());
        }
    }

    @Test
    void customerCannotChangeBusinessSettings() throws Exception {
        Customer c = TestFixtures.customer(customers, encoder);
        var session = TestFixtures.login(mvc, c.getEmail(), "CUSTOMER");
        mvc.perform(patch("/owner/api/business/ordering-status").session(session).with(csrf())
                .contentType("application/json").content("{\"acceptingOrders\":false}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownerMutationRequiresCsrfToken() throws Exception {
        Staff owner = TestFixtures.staff(staff, encoder, "OWNER");
        var session = TestFixtures.login(mvc, owner.getEmail(), "OWNER");
        mvc.perform(patch("/owner/api/business/ordering-status").session(session)
                .contentType("application/json").content("{\"acceptingOrders\":false}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void authorizedOwnerCanAccessManagementPages() throws Exception {
        Staff owner = TestFixtures.staff(staff, encoder, "OWNER");
        var session = TestFixtures.login(mvc, owner.getEmail(), "OWNER");
        for (String path : new String[]{"/owner/products", "/owner/inventory", "/owner/promotions",
                "/owner/business-hours", "/owner/staff", "/owner/bulk-orders", "/owner/branding", "/owner/faqs", "/owner/customer-reviews"}) {
            mvc.perform(get(path).session(session)).andExpect(status().isOk());
        }
    }

    @Test
    void guestsCanBrowsePublicPagesAndCatalogues() throws Exception {
        for (String path : new String[]{"/products", "/faq", "/reviews", "/bulk-orders", "/gift-recipient",
                "/customer/api/products", "/api/faqs", "/api/reviews", "/api/business/information"}) {
            mvc.perform(get(path)).andExpect(status().isOk());
        }
    }
}
