package com.cookiegram.service;

import com.cookiegram.TestFixtures;
import com.cookiegram.model.*;
import com.cookiegram.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:businessregression;DB_CLOSE_DELAY=-1")
@Transactional
class SupportAndBulkTests {
    @Autowired private CustomerSupportService support;
    @Autowired private CustomerRepository customers;
    @Autowired private PasswordEncoder encoder;
    @Autowired private OrderService orders;
    @Autowired private OrderRepository orderRepository;
    @Autowired private ProductRepository products;
    @Autowired private BulkOrderService bulk;

    private Customer customer() {
        return TestFixtures.customer(customers, encoder);
    }

    private Order completedOrder(Customer customer) {
        Order o = TestFixtures.pickup(orders);
        o.setCustomer(customer);
        o.setEmail(customer.getEmail());
        o.setStatus("Completed");
        o.setPaymentStatus("Paid");
        return orderRepository.saveAndFlush(o);
    }

    @Test
    void faqPublicationAndRemovalSynchronizeWithPublicList() {
        var published = support.saveFaq(null, new CustomerSupportService.FaqInput("Pickup question", "Pickup answer", "Orders", 1, true));
        var hidden = support.saveFaq(null, new CustomerSupportService.FaqInput("Draft question", "Draft answer", "Orders", 2, false));
        assertTrue(support.listFaqs(true).stream().anyMatch(f -> f.getId().equals(published.getId())));
        assertFalse(support.listFaqs(true).stream().anyMatch(f -> f.getId().equals(hidden.getId())));
        support.removeFaq(published.getId());
        assertFalse(support.listFaqs(true).stream().anyMatch(f -> f.getId().equals(published.getId())));
    }

    @Test
    void faqRejectsMissingAnswer() {
        assertThrows(IllegalArgumentException.class, () -> support.saveFaq(null,
                new CustomerSupportService.FaqInput("Question", "", "Orders", 0, true)));
    }

    @Test
    void inquiryAndRepliesRemainLinkedToCustomer() {
        var c = customer();
        var inquiry = support.submitInquiry(c.getEmail(), new CustomerSupportService.InquiryInput("Orders", "Pickup question", "Can I collect early?"));
        support.reply(inquiry.getId(), null, new CustomerSupportService.ReplyInput("Please use your time slot."));
        assertEquals("Awaiting Customer Response", support.customerInquiry(c.getEmail(), inquiry.getId()).getStatus());
        support.reply(inquiry.getId(), c.getEmail(), new CustomerSupportService.ReplyInput("Thank you."));
        assertEquals(2, support.inquiryReplies(inquiry.getId(), c.getEmail()).size());
        assertEquals("In Progress", support.customerInquiry(c.getEmail(), inquiry.getId()).getStatus());
    }

    @Test
    void anotherCustomerCannotReadInquiry() {
        var owner = customer();
        var other = customer();
        var inquiry = support.submitInquiry(owner.getEmail(), new CustomerSupportService.InquiryInput("Orders", "Private question", "Private message"));
        assertTrue(support.customerInquiries(other.getEmail()).isEmpty());
        assertThrows(SecurityException.class, () -> support.inquiryReplies(inquiry.getId(), other.getEmail()));
    }

    @Test
    void incompleteInquiryIsRejected() {
        var c = customer();
        assertThrows(IllegalArgumentException.class, () -> support.submitInquiry(c.getEmail(),
                new CustomerSupportService.InquiryInput("Orders", "", "Message")));
    }

    @Test
    void completedOrderReviewCanBeEditedAndBusinessReplyAppearsPublicly() {
        var c = customer();
        var order = completedOrder(c);
        var review = support.submitReview(c.getEmail(), new CustomerSupportService.ReviewInput(order.getId(), 5, "Great cookie", "Test reviewer"));
        assertEquals(5, review.rating());
        support.editCustomerReview(c.getEmail(), review.id(), new CustomerSupportService.ReviewEditInput(4, "Updated review", "Test reviewer"));
        support.reviewReply(review.id(), new CustomerSupportService.ReplyInput("Thank you!"));
        var publicReview = support.publicReviews().stream().filter(r -> r.id().equals(review.id())).findFirst().orElseThrow();
        assertEquals(4, publicReview.rating());
        assertEquals("Thank you!", publicReview.businessReply());
        support.removeCustomerReview(c.getEmail(), review.id());
        assertFalse(support.publicReviews().stream().anyMatch(r -> r.id().equals(review.id())));
    }

    @Test
    void duplicateReviewIsRejected() {
        var c = customer();
        var order = completedOrder(c);
        var input = new CustomerSupportService.ReviewInput(order.getId(), 5, "Great cookie");
        support.submitReview(c.getEmail(), input);
        assertThrows(IllegalArgumentException.class, () -> support.submitReview(c.getEmail(), input));
    }

    @Test
    void ratingOutsideRangeIsRejected() {
        var c = customer();
        var order = completedOrder(c);
        assertThrows(IllegalArgumentException.class, () -> support.submitReview(c.getEmail(),
                new CustomerSupportService.ReviewInput(order.getId(), 6, "Invalid rating")));
    }

    @Test
    void anotherCustomerCannotEditReview() {
        var c = customer();
        var other = customer();
        var order = completedOrder(c);
        var review = support.submitReview(c.getEmail(), new CustomerSupportService.ReviewInput(order.getId(), 5, "Great cookie"));
        assertThrows(SecurityException.class, () -> support.editCustomerReview(other.getEmail(), review.id(),
                new CustomerSupportService.ReviewEditInput(1, "Unauthorized edit", null)));
    }

    private Long productId() {
        return products.findByNameIgnoreCase("Chocolate Chip Cookie Pizza").orElseThrow().getId();
    }

    @Test
    void bulkOrderIsVisibleOnlyToRequestingCustomer() {
        var c = customer();
        var other = customer();
        var request = bulk.submit(c.getEmail(), new BulkOrderService.BulkInput(productId(), 13, "Business event", "Thirteen cookies",
                TestFixtures.futureDate(), "12:00", "Pickup"));
        assertEquals("Pending", request.getStatus());
        assertTrue(bulk.customerList(c.getEmail()).stream().anyMatch(r -> r.getId().equals(request.getId())));
        assertFalse(bulk.customerList(other.getEmail()).stream().anyMatch(r -> r.getId().equals(request.getId())));
        assertEquals("Under Review", bulk.review(request.getId(), new BulkOrderService.ReviewInput("Under Review", "Reviewing stock")).getStatus());
    }

    @Test
    void bulkOrderRejectsRegularQuantity() {
        var c = customer();
        assertThrows(IllegalArgumentException.class, () -> bulk.submit(c.getEmail(), new BulkOrderService.BulkInput(
                productId(), 12, "Business", "Test", TestFixtures.futureDate(), "12:00", "Pickup")));
    }

    @Test
    void guestBulkRequestUsesPrivateTrackingToken() {
        var result = bulk.submitGuest(new BulkOrderService.GuestBulkInput(productId(), 13, "Birthday", "Test bulk",
                TestFixtures.futureDate(), "12:00", "Pickup", "Test", "Guest", "guest@cookiegram.test", "4165551234"));
        assertEquals(result.request().id(), bulk.trackGuest(result.trackingToken()).id());
        assertThrows(IllegalArgumentException.class, () -> bulk.trackGuest("x".repeat(72)));
    }
}
