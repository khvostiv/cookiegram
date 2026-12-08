package com.cookiegram.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Objects;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import com.cookiegram.model.*;
import com.cookiegram.repository.*;

@Service
@RequiredArgsConstructor
public class CustomerSupportService {

    private final FaqRepository faqs;
    private final CustomerInquiryRepository inquiries;
    private final InquiryReplyRepository replies;
    private final CustomerReviewRepository reviews;
    private final CustomerRepository customers;
    private final OrderRepository orders;
    private final StaffRepository staff;

    public record FaqInput(
            String question,
            String answer,
            String category,
            Integer displayOrder,
            Boolean published) {
    }

    public record InquiryInput(
            String category,
            String subject,
            String message) {
    }

    public record InquiryUpdate(
            String status,
            String priority,
            Long assignedStaffId,
            LocalDate responseDeadline) {
    }

    public record ReplyInput(String message) {
    }

    public record ReviewInput(
            Long orderId,
            Integer rating,
            String comments,
            String displayName) {

        public ReviewInput(
                Long orderId,
                Integer rating,
                String comments) {
            this(orderId, rating, comments, null);
        }
    }

    public record PublicReviewInput(
            String orderNumber,
            String email,
            Integer rating,
            String comments,
            String displayName,
            String photoData) {
    }

    public record ReviewView(
            Long id,
            String displayName,
            String productName,
            int rating,
            String comments,
            String businessReply,
            Instant createdAt,
            String photoData) {
    }

    public record ReviewModeration(
            Boolean hidden,
            String reason) {
    }

    public record IssueInput(
            String status,
            String category,
            String priority,
            String internalNotes,
            String resolution) {
    }

    public record EligibleReviewOrder(
            Long id,
            String orderNumber,
            String productName,
            LocalDate requiredDate) {
    }

    public record OwnReviewView(
            Long id,
            Long orderId,
            String displayName,
            String productName,
            int rating,
            String comments,
            String businessReply,
            Instant createdAt,
            String status) {
    }

    public record ReviewEditInput(
            Integer rating,
            String comments,
            String displayName) {
    }

    public record CustomerInquiryStatusInput(String status) {
    }

    @Transactional
    public ReviewView submitPublicReview(
            String authenticatedEmail,
            PublicReviewInput input,
            HttpSession session) {

        String number = required(input.orderNumber(), 100)
                .toUpperCase(Locale.ROOT);

        String email = required(input.email(), 254);

        Order found = orders.findByOrderNumber(number)
                .orElseThrow(() ->
                        new SecurityException("Order unavailable."));

        Order order = orders.findByIdForUpdate(found.getId())
                .orElseThrow(() ->
                        new SecurityException("Order unavailable."));

        if (!email.equalsIgnoreCase(order.getEmail())) {
            throw new SecurityException("Order unavailable.");
        }

        Long customerId = null;

        if (order.getCustomer() != null) {

            if (authenticatedEmail == null ||
                    !authenticatedEmail.equalsIgnoreCase(
                            order.getCustomer().getEmail())) {

                throw new SecurityException(
                        "Please sign in with the account used for this order.");
            }

            customerId = order.getCustomer().getId();

        } else if (!Boolean.TRUE.equals(
                session.getAttribute(
                        "cookiegram.guest.order." + order.getId()))) {

            throw new SecurityException(
                    "Please use the browser session used to place your guest order.");
        }

        if (!"Completed".equalsIgnoreCase(order.getStatus())) {
            throw new IllegalArgumentException(
                    "Only completed orders may be reviewed.");
        }

        if (reviews.existsByOrderId(order.getId())) {
            throw new IllegalArgumentException(
                    "This order already has a review.");
        }

        if (input.rating() == null ||
                input.rating() < 1 ||
                input.rating() > 5) {

            throw new IllegalArgumentException(
                    "Rating must be between 1 and 5.");
        }

        CustomerReview review = new CustomerReview();

        review.setOrderId(order.getId());
        review.setCustomerId(customerId);
        review.setDisplayName(required(input.displayName(), 50));
        review.setProductName(required(order.getProductName(), 255));
        review.setRating(input.rating());
        review.setComments(required(input.comments(), 2000));
        review.setPhotoData(validateReviewPhoto(input.photoData()));

        return view(reviews.save(review));
    }

    @Transactional(readOnly = true)
    public List<Faq> listFaqs(boolean publicOnly) {

        return publicOnly
                ? faqs.findByPublishedTrueAndArchivedFalseOrderByDisplayOrderAscIdAsc()
                : faqs.findByArchivedFalseOrderByDisplayOrderAscIdAsc();
    }

    @Transactional
    public Faq saveFaq(Long id, FaqInput i) {

        Faq f = id == null
                ? new Faq()
                : faqs.findById(id)
                    .filter(x -> !x.isArchived())
                    .orElseThrow(() ->
                            new IllegalArgumentException("FAQ not found."));

        f.setQuestion(required(i.question(), 300));
        f.setAnswer(required(i.answer(), 4000));
        f.setCategory(required(i.category(), 100));

        if (i.displayOrder() == null || i.displayOrder() < 0) {
            throw new IllegalArgumentException(
                    "Display order must be nonnegative.");
        }

        f.setDisplayOrder(i.displayOrder());
        f.setPublished(Boolean.TRUE.equals(i.published()));

        return faqs.save(f);
    }

    @Transactional
    public void removeFaq(Long id) {

        Faq f = faqs.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("FAQ not found."));

        f.setArchived(true);
        f.setPublished(false);

        faqs.save(f);
    }

    @Transactional
    public CustomerInquiry submitInquiry(
            String email,
            InquiryInput i) {

        CustomerInquiry q = new CustomerInquiry();

        q.setCustomerId(customerId(email));
        q.setCategory(required(i.category(), 100));
        q.setSubject(required(i.subject(), 200));
        q.setMessage(required(i.message(), 4000));

        return inquiries.save(q);
    }

    @Transactional(readOnly = true)
    public List<CustomerInquiry> ownerInquiries() {
        return inquiries.findAll();
    }

    @Transactional(readOnly = true)
    public List<CustomerInquiry> customerInquiries(String email) {

        return inquiries.findByCustomerIdOrderByIdDesc(
                customerId(email));
    }

    @Transactional(readOnly = true)
    public List<InquiryReply> inquiryReplies(
            Long id,
            String email) {

        CustomerInquiry q = inquiry(id);

        if (email != null) {
            checkOwner(q, email);
        }

        return replies.findByInquiryIdOrderByIdAsc(id);
    }

    @Transactional
    public CustomerInquiry updateInquiry(
            Long id,
            InquiryUpdate i) {

        CustomerInquiry q = inquiry(id);

        String status = required(i.status(), 30);

        if (!Set.of(
                "New",
                "Assigned",
                "In Progress",
                "Awaiting Customer Response",
                "Resolved").contains(status)) {

            throw new IllegalArgumentException(
                    "Invalid inquiry status.");
        }

        String priority = required(i.priority(), 20);

        if (!Set.of(
                "Low",
                "Normal",
                "High",
                "Urgent").contains(priority)) {

            throw new IllegalArgumentException("Invalid priority.");
        }

        if (i.assignedStaffId() != null) {

            staff.findByIdForUpdate(i.assignedStaffId())
                    .filter(Staff::isActive)
                    .filter(member ->
                            member.hasPermission("RESPOND_INQUIRIES"))
                    .orElseThrow(() ->
                            new IllegalArgumentException(
                                    "Select an active staff member with inquiry permissions."));
        }

        if ("Assigned".equals(status) &&
                i.assignedStaffId() == null) {

            throw new IllegalArgumentException(
                    "An assigned inquiry needs a staff member.");
        }

        q.setStatus(status);
        q.setPriority(priority);
        q.setAssignedStaffId(i.assignedStaffId());
        q.setResponseDeadline(i.responseDeadline());

        return inquiries.save(q);
    }

    @Transactional
    public InquiryReply reply(
            Long id,
            String email,
            ReplyInput i) {

        CustomerInquiry q = inquiry(id);

        if (email != null) {
            checkOwner(q, email);
        }

        if ("Resolved".equalsIgnoreCase(q.getStatus())) {

            throw new IllegalArgumentException(
                    "Reopen the inquiry before sending a reply.");
        }

        InquiryReply r = new InquiryReply();

        r.setInquiryId(id);
        r.setAuthorRole(email == null ? "OWNER" : "CUSTOMER");
        r.setMessage(required(i.message(), 4000));

        q.setStatus(email == null
                ? "Awaiting Customer Response"
                : "In Progress");

        inquiries.save(q);

        return replies.save(r);
    }

    @Transactional
    public ReviewView submitReview(
            String email,
            ReviewInput i) {

        if (i.orderId() == null ||
                i.rating() == null ||
                i.rating() < 1 ||
                i.rating() > 5) {

            throw new IllegalArgumentException(
                    "Order and rating from 1 to 5 are required.");
        }

        Order o = orders.findByIdForUpdate(i.orderId())
                .orElseThrow(() ->
                        new SecurityException("Order unavailable."));

        if (orders.findByIdAndCustomer_EmailIgnoreCase(
                i.orderId(), email).isEmpty()) {

            throw new SecurityException("Order unavailable.");
        }

        if (!"Completed".equalsIgnoreCase(o.getStatus())) {

            throw new IllegalArgumentException(
                    "Only completed orders may be reviewed.");
        }

        if (reviews.existsByOrderId(i.orderId())) {

            throw new IllegalArgumentException(
                    "This order already has a review.");
        }

        Customer c = customers.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new SecurityException("Account unavailable."));

        CustomerReview r = new CustomerReview();

        r.setOrderId(o.getId());
        r.setCustomerId(c.getId());

        r.setDisplayName(i.displayName() == null
                ? required(c.getFirstName(), 100)
                : required(i.displayName(), 50));

        r.setProductName(required(o.getProductName(), 255));
        r.setRating(i.rating());
        r.setComments(required(i.comments(), 2000));

        return view(reviews.save(r));
    }

    @Transactional(readOnly = true)
    public List<ReviewView> publicReviews() {

        return reviews.findByHiddenFalseOrderByIdDesc()
                .stream()
                .filter(r -> !r.isWithdrawn())
                .map(this::view)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CustomerReview> ownerReviews() {
        return reviews.findAll();
    }

    @Transactional
    public CustomerReview reviewReply(
            Long id,
            ReplyInput i) {

        CustomerReview r = review(id);

        r.setBusinessReply(required(i.message(), 2000));

        return reviews.save(r);
    }

    @Transactional
    public CustomerReview removeReviewReply(Long id) {

        CustomerReview r = review(id);

        r.setBusinessReply(null);

        return reviews.save(r);
    }

    @Transactional
    public CustomerReview moderate(
            Long id,
            ReviewModeration i) {

        CustomerReview r = review(id);

        if (r.isWithdrawn()) {

            throw new IllegalArgumentException(
                    "A withdrawn customer review cannot be restored.");
        }

        if (i.hidden() == null) {

            throw new IllegalArgumentException(
                    "Moderation action required.");
        }

        String reason = required(i.reason(), 500);

        if (i.hidden() &&
                !Set.of(
                        "Spam",
                        "Abusive language",
                        "Inappropriate content",
                        "Private information",
                        "Other policy violation").contains(reason)) {

            throw new IllegalArgumentException(
                    "Select an approved moderation reason. Rating alone is not a reason.");
        }

        r.setHidden(i.hidden());
        r.setModerationReason(reason);

        return reviews.save(r);
    }

    @Transactional
    public CustomerReview issue(
            Long id,
            IssueInput i) {

        CustomerReview r = review(id);

        String status = required(i.status(), 40);

        if (!Set.of(
                "Open",
                "Under Review",
                "Awaiting Customer Response",
                "In Progress",
                "Resolved").contains(status)) {

            throw new IllegalArgumentException(
                    "Invalid issue status.");
        }

        String priority = required(i.priority(), 20);

        if (!Set.of(
                "Low",
                "Normal",
                "High",
                "Urgent").contains(priority)) {

            throw new IllegalArgumentException(
                    "Invalid priority.");
        }

        r.setIssueStatus(status);
        r.setIssueCategory(required(i.category(), 100));
        r.setPriority(priority);
        r.setInternalNotes(optional(i.internalNotes(), 4000));

        r.setResolution("Resolved".equals(status)
                ? required(i.resolution(), 2000)
                : optional(i.resolution(), 2000));

        r.setResolvedAt("Resolved".equals(status)
                ? Instant.now()
                : null);

        return reviews.save(r);
    }

    private ReviewView view(CustomerReview r) {

        return new ReviewView(
                r.getId(),
                r.getDisplayName(),
                r.getProductName(),
                r.getRating(),
                r.getComments(),
                r.getBusinessReply(),
                r.getCreatedAt(),
                r.getPhotoData());
    }

    private CustomerReview review(Long id) {

        return reviews.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Review not found."));
    }

    private CustomerInquiry inquiry(Long id) {

        return inquiries.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Inquiry not found."));
    }

    private Long customerId(String email) {

        return customers.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new SecurityException(
                                "Account unavailable."))
                .getId();
    }

    private void checkOwner(
            CustomerInquiry q,
            String email) {

        if (!q.getCustomerId().equals(customerId(email))) {

            throw new SecurityException(
                    "Inquiry unavailable.");
        }
    }

    private static String required(String s, int max) {

        if (s == null ||
                s.isBlank() ||
                s.trim().length() > max) {

            throw new IllegalArgumentException(
                    "Required field missing or exceeds "
                            + max + " characters.");
        }

        return s.trim();
    }

    private static String optional(String s, int max) {

        if (s != null && s.length() > max) {

            throw new IllegalArgumentException(
                    "Field exceeds " + max + " characters.");
        }

        return s == null ? null : s.trim();
    }

    @Transactional(readOnly = true)
    public List<CustomerInquiry> assignedInquiries(String email) {

        return inquiries.findByAssignedStaffIdOrderByIdDesc(
                activeStaffId(email));
    }

    @Transactional(readOnly = true)
    public List<InquiryReply> assignedReplies(
            Long id,
            String email) {

        checkAssignment(id, email);

        return replies.findByInquiryIdOrderByIdAsc(id);
    }

    @Transactional
    public InquiryReply assignedReply(
            Long id,
            String email,
            ReplyInput input) {

        CustomerInquiry q = checkAssignment(id, email);

        if ("Resolved".equalsIgnoreCase(q.getStatus())) {

            throw new IllegalArgumentException(
                    "Reopen the inquiry before sending a reply.");
        }

        InquiryReply r = new InquiryReply();

        r.setInquiryId(id);
        r.setAuthorRole("STAFF");
        r.setMessage(required(input.message(), 4000));

        q.setStatus("Awaiting Customer Response");

        inquiries.save(q);

        return replies.save(r);
    }

    private Long activeStaffId(String email) {

        return staff.findByEmailIgnoreCase(email)
                .filter(Staff::isActive)
                .filter(member ->
                        member.hasPermission("RESPOND_INQUIRIES"))
                .orElseThrow(() ->
                        new SecurityException(
                                "Staff inquiry access unavailable."))
                .getId();
    }

    private CustomerInquiry checkAssignment(
            Long id,
            String email) {

        CustomerInquiry q = inquiry(id);

        if (!Objects.equals(
                q.getAssignedStaffId(),
                activeStaffId(email))) {

            throw new SecurityException(
                    "Inquiry unavailable.");
        }

        return q;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> reviewSummary() {

        var list = reviews.findAll();

        var visible = list.stream()
                .filter(r -> !r.isHidden())
                .toList();

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("total", list.size());
        result.put("published", visible.size());

        result.put("averageRating",
                visible.stream()
                        .mapToInt(CustomerReview::getRating)
                        .average()
                        .orElse(0));

        Map<Integer, Long> distribution = new LinkedHashMap<>();

        for (int i = 1; i <= 5; i++) {

            final int rating = i;

            distribution.put(
                    i,
                    visible.stream()
                            .filter(r -> r.getRating() == rating)
                            .count());
        }

        result.put("ratingDistribution", distribution);

        result.put("unanswered",
                list.stream()
                        .filter(r ->
                                r.getBusinessReply() == null ||
                                r.getBusinessReply().isBlank())
                        .count());

        result.put("unresolvedIssues",
                list.stream()
                        .filter(r ->
                                !Set.of("None", "Resolved")
                                        .contains(r.getIssueStatus()))
                        .count());

        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> supportSummary() {

        var f = listFaqs(false);
        var q = inquiries.findAll();

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("totalFaqs", f.size());

        result.put("publishedFaqs",
                f.stream()
                        .filter(Faq::isPublished)
                        .count());

        result.put("draftFaqs",
                f.stream()
                        .filter(x -> !x.isPublished())
                        .count());

        result.put("totalInquiries", q.size());

        for (String status : List.of(
                "New",
                "Assigned",
                "In Progress",
                "Awaiting Customer Response",
                "Resolved")) {

            result.put(status,
                    q.stream()
                            .filter(x ->
                                    status.equals(x.getStatus()))
                            .count());
        }

        return result;
    }

    @Transactional(readOnly = true)
    public List<EligibleReviewOrder> eligibleReviewOrders(
            String email) {

        customerId(email);

        return orders
                .findByCustomer_EmailIgnoreCaseOrderByRequiredDateDesc(email)
                .stream()
                .filter(o ->
                        "Completed".equalsIgnoreCase(o.getStatus()))
                .filter(o ->
                        !reviews.existsByOrderId(o.getId()))
                .map(o -> new EligibleReviewOrder(
                        o.getId(),
                        o.getOrderNumber(),
                        o.getProductName(),
                        o.getRequiredDate()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OwnReviewView> customerReviews(String email) {

        Long id = customerId(email);

        return reviews.findByCustomerIdOrderByIdDesc(id)
                .stream()
                .filter(r -> !r.isWithdrawn())
                .map(this::ownReviewView)
                .toList();
    }

    @Transactional
    public OwnReviewView editCustomerReview(
            String email,
            Long id,
            ReviewEditInput input) {

        CustomerReview r = ownedReview(email, id);

        if (input.rating() == null ||
                input.rating() < 1 ||
                input.rating() > 5) {

            throw new IllegalArgumentException(
                    "Rating must be between 1 and 5.");
        }

        r.setRating(input.rating());

        r.setComments(
                required(input.comments(), 2000));

        if (input.displayName() != null) {

            r.setDisplayName(
                    required(input.displayName(), 50));
        }

        return ownReviewView(reviews.save(r));
    }

    @Transactional
    public void removeCustomerReview(
            String email,
            Long id) {

        CustomerReview r = ownedReview(email, id);

        r.setWithdrawn(true);
        r.setHidden(true);

        reviews.save(r);
    }

    private CustomerReview ownedReview(
            String email,
            Long id) {

        Long customer = customerId(email);

        CustomerReview r = reviews.findById(id)
                .orElseThrow(() ->
                        new SecurityException(
                                "Review unavailable."));

        if (!customer.equals(r.getCustomerId()) ||
                r.isWithdrawn()) {

            throw new SecurityException(
                    "Review unavailable.");
        }

        return r;
    }

    private OwnReviewView ownReviewView(CustomerReview r) {

        return new OwnReviewView(
                r.getId(),
                r.getOrderId(),
                r.getDisplayName(),
                r.getProductName(),
                r.getRating(),
                r.getComments(),
                r.getBusinessReply(),
                r.getCreatedAt(),
                r.isHidden() ? "Hidden" : "Published");
    }

    @Transactional(readOnly = true)
    public CustomerInquiry customerInquiry(
            String email,
            Long id) {

        CustomerInquiry q = inquiry(id);

        checkOwner(q, email);

        return q;
    }

    @Transactional
    public CustomerInquiry customerInquiryStatus(
            String email,
            Long id,
            CustomerInquiryStatusInput input) {

        CustomerInquiry q = inquiry(id);

        checkOwner(q, email);

        if ("Resolved".equalsIgnoreCase(input.status())) {

            q.setStatus("Resolved");

        } else if ("Reopen".equalsIgnoreCase(input.status())) {

            if (!"Resolved".equalsIgnoreCase(q.getStatus())) {

                throw new IllegalArgumentException(
                        "Only resolved inquiries can be reopened.");
            }

            q.setStatus("New");
            q.setAssignedStaffId(null);
            q.setResponseDeadline(null);

        } else {

            throw new IllegalArgumentException(
                    "Unsupported inquiry status.");
        }

        return inquiries.save(q);
    }
    
    private String validateReviewPhoto(String data) {

        if (data == null || data.isBlank()) {
            return null;
        }

        try {
            if (data.length() > 1_400_000 ||
                    !(data.startsWith("data:image/png;base64,")
                    || data.startsWith("data:image/jpeg;base64,"))) {
                throw new IllegalArgumentException();
            }

            byte[] bytes = java.util.Base64.getDecoder()
                    .decode(data.substring(data.indexOf(',') + 1));

            if (bytes.length > 1024 * 1024) {
                throw new IllegalArgumentException();
            }

            try (var stream = javax.imageio.ImageIO.createImageInputStream(
                    new java.io.ByteArrayInputStream(bytes))) {

                var readers = javax.imageio.ImageIO.getImageReaders(stream);

                if (!readers.hasNext()) {
                    throw new IllegalArgumentException();
                }

                var reader = readers.next();

                try {
                    reader.setInput(stream);

                    String format = reader.getFormatName();

                    if (!format.equalsIgnoreCase("PNG")
                            && !format.equalsIgnoreCase("JPEG")) {
                        throw new IllegalArgumentException();
                    }

                    if (reader.getWidth(0) > 2048
                            || reader.getHeight(0) > 2048) {
                        throw new IllegalArgumentException();
                    }

                    var image = reader.read(0);
                    var output = new java.io.ByteArrayOutputStream();

                    if (!javax.imageio.ImageIO.write(image, "png", output)
                            || output.size() > 2 * 1024 * 1024) {
                        throw new IllegalArgumentException();
                    }

                    return "data:image/png;base64,"
                            + java.util.Base64.getEncoder()
                                    .encodeToString(output.toByteArray());

                } finally {
                    reader.dispose();
                }
            }

        } catch (Exception e) {
            throw new IllegalArgumentException(
                    "Upload a valid JPG or PNG photo up to 1 MB "
                    + "and 2048 x 2048 pixels.");
        }
    }
}