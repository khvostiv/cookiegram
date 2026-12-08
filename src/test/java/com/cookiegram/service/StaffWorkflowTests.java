package com.cookiegram.service;

import com.cookiegram.TestFixtures;
import com.cookiegram.model.*;
import com.cookiegram.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:staffregression;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@Transactional
class StaffWorkflowTests {
    @Autowired private MockMvc mvc;
    @Autowired private StaffRepository staff;
    @Autowired private OrderRepository repository;
    @Autowired private OrderService orders;
    @Autowired private StaffOrderService workflow;
    @Autowired private PasswordEncoder encoder;

    private Staff member(String role) {
        return TestFixtures.staff(staff, encoder, role);
    }

    // Construct a paid, ready delivery fixture without calling the external payment provider.
    private Order delivery(Staff driver) {
        Order order = TestFixtures.pickup(orders);
        order.setOrderMethod("GTA Delivery");
        order.setPaymentMethod("Online Card");
        order.setPaymentStatus("Paid");
        order.setStatus("Ready");
        order.setDeliveryStreet("123 King Street West");
        order.setDeliveryCity("Toronto");
        order.setDeliveryProvince("Ontario");
        order.setDeliveryPostalCode("M5V 3A8");
        order.setDeliveryStaffId(driver.getId());
        return repository.saveAndFlush(order);
    }

    @Test
    void orderTakingStaffCanOpenDashboardAndOrderList() throws Exception {
        Staff employee = member("ORDER_TAKING");
        var session = TestFixtures.login(mvc, employee.getEmail(), "ORDER_TAKING");
        mvc.perform(get("/order-taking").session(session)).andExpect(status().isOk());
        mvc.perform(get("/order-taking/orders").session(session)).andExpect(status().isOk());
        mvc.perform(get("/order-taking/api/orders").session(session)).andExpect(status().isOk());
    }

    @Test
    void orderTakingStaffCanReadSavedOrderButNotOwnerFinancialPage() throws Exception {
        Staff employee = member("ORDER_TAKING");
        Order order = TestFixtures.pickup(orders);
        assertEquals(order.getOrderNumber(), workflow.customerOrderDetails(order.getId(), employee.getEmail()).get("orderNumber"));
        var session = TestFixtures.login(mvc, employee.getEmail(), "ORDER_TAKING");
        mvc.perform(get("/owner/api/payments/summary").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/owner/api/business").session(session)).andExpect(status().isForbidden());
    }

    @Test
    void orderTakingPermissionCanBeRemoved() throws Exception {
        Staff employee = member("ORDER_TAKING");
        employee.setPermissionCodes("");
        staff.saveAndFlush(employee);
        var session = TestFixtures.login(mvc, employee.getEmail(), "ORDER_TAKING");
        mvc.perform(get("/order-taking/api/orders").session(session)).andExpect(status().isForbidden());
    }

    @Test
    void deliveryStaffCanOpenDashboardAndAssignedOrder() throws Exception {
        Staff driver = member("DELIVERY");
        Order order = delivery(driver);
        var session = TestFixtures.login(mvc, driver.getEmail(), "DELIVERY");
        mvc.perform(get("/delivery").session(session)).andExpect(status().isOk());
        mvc.perform(get("/delivery/api/orders/" + order.getId()).session(session)).andExpect(status().isOk());
        assertEquals("123 King Street West", workflow.deliveryDetails(order.getId(), driver.getEmail()).get("deliveryAddress"));
    }

    @Test
    void deliveryListDoesNotExposeOtherDriversAssignments() {
        Staff driver = member("DELIVERY");
        Staff other = member("DELIVERY");
        Order assigned = delivery(driver);
        Order unassigned = delivery(other);
        var list = workflow.assignedDeliveries(driver.getEmail());
        assertTrue(list.stream().anyMatch(o -> assigned.getId().equals(o.get("id"))));
        assertFalse(list.stream().anyMatch(o -> unassigned.getId().equals(o.get("id"))));
        assertThrows(SecurityException.class, () -> workflow.deliveryDetails(unassigned.getId(), driver.getEmail()));
    }

    @Test
    void validDeliveryTransitionsAreSavedAndRecorded() {
        Staff driver = member("DELIVERY");
        Order order = delivery(driver);
        workflow.updateDelivery(order.getId(), new StaffOrderService.DeliveryUpdate("Out for Delivery", null, null), driver.getEmail());
        assertEquals("Out for Delivery", repository.findById(order.getId()).orElseThrow().getStatus());
        workflow.updateDelivery(order.getId(), new StaffOrderService.DeliveryUpdate("Delivered", null, null), driver.getEmail());
        assertEquals("Completed", repository.findById(order.getId()).orElseThrow().getStatus());
        assertNotNull(order.getDeliveredAt());
        assertTrue(orders.getOrderStatusHistory(order.getId()).stream().anyMatch(h -> "Completed".equals(h.getNewStatus())));
        assertThrows(IllegalArgumentException.class, () -> workflow.updateDelivery(order.getId(),
                new StaffOrderService.DeliveryUpdate("Delivered", null, null), driver.getEmail()));
    }

    @Test
    void unpaidDeliveryCannotBeDispatched() {
        Staff driver = member("DELIVERY");
        Order order = delivery(driver);
        order.setPaymentStatus("Payment Pending");
        repository.saveAndFlush(order);
        assertThrows(IllegalArgumentException.class, () -> workflow.updateDelivery(order.getId(),
                new StaffOrderService.DeliveryUpdate("Out for Delivery", null, null), driver.getEmail()));
    }

    @Test
    void deliveryCannotBeCompletedBeforeDispatch() {
        Staff driver = member("DELIVERY");
        Order order = delivery(driver);
        assertThrows(IllegalArgumentException.class, () -> workflow.updateDelivery(order.getId(),
                new StaffOrderService.DeliveryUpdate("Delivered", null, null), driver.getEmail()));
    }

    @Test
    void cancelledDeliveryCannotBeUpdated() {
        Staff driver = member("DELIVERY");
        Order order = delivery(driver);
        order.setStatus("Cancelled");
        repository.saveAndFlush(order);
        assertThrows(IllegalArgumentException.class, () -> workflow.updateDelivery(order.getId(),
                new StaffOrderService.DeliveryUpdate("Out for Delivery", null, null), driver.getEmail()));
    }
}
