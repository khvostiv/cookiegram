package com.cookiegram;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import com.cookiegram.model.Customer;
import com.cookiegram.model.Order;
import com.cookiegram.model.Staff;
import com.cookiegram.repository.CustomerRepository;
import com.cookiegram.repository.StaffRepository;
import com.cookiegram.service.OrderService;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;

public final class TestFixtures {
    public static final String PASSWORD = "CookieGramTest123!";
    private TestFixtures() {}

    public static Staff staff(StaffRepository repository, PasswordEncoder encoder, String role) {
        Staff staff = new Staff();
        staff.setFirstName("Test");
        staff.setLastName(role);
        staff.setEmail(role.toLowerCase() + "-" + UUID.randomUUID() + "@cookiegram.test");
        staff.setPassword(encoder.encode(PASSWORD));
        staff.setRole(role);
        staff.setActive(true);
        return repository.saveAndFlush(staff);
    }

    public static Customer customer(CustomerRepository repository, PasswordEncoder encoder) {
        Customer customer = new Customer();
        customer.setFirstName("Test");
        customer.setLastName("Customer");
        customer.setEmail("customer-" + UUID.randomUUID() + "@cookiegram.test");
        customer.setPassword(encoder.encode(PASSWORD));
        return repository.saveAndFlush(customer);
    }

    public static MockHttpSession login(MockMvc mvc, String email, String role) throws Exception {
        return (MockHttpSession) mvc.perform(formLogin().user(email).password(PASSWORD))
                .andExpect(authenticated().withRoles(role))
                .andReturn().getRequest().getSession(false);
    }

    public static LocalDate futureDate() {
        return LocalDate.now(ZoneId.of("America/Toronto")).plusDays(3);
    }

    public static Order pickup(OrderService service) {
        Order order = new Order();
        order.setIcingColor("Blue");
        order.setCookieMessage("Test order");
        order.setQuantity(1);
        order.setOrderMethod("Pickup");
        order.setRequiredDate(futureDate());
        order.setRequiredTime("12:00");
        order.setFirstName("Test");
        order.setLastName("Guest");
        order.setEmail("guest@cookiegram.test");
        order.setPhone("4165551234");
        return service.createCheckoutOrder(order, "PAY_AT_PICKUP", UUID.randomUUID().toString());
    }
}
