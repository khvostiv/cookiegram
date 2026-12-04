package com.cookiegram.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import com.cookiegram.model.*;
import com.cookiegram.repository.*;

/**
 * FAQ, inquiry, verified purchase review and complaint operations. 
 */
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

	public record FaqInput(String question, String answer, String category, Integer displayOrder, Boolean published) {
	}

	public record InquiryInput(String category, String subject, String message) {
	}

	public record InquiryUpdate(String status, String priority, Long assignedStaffId, LocalDate responseDeadline) {
	}

	public record ReplyInput(String message) {
	}

	public record ReviewInput(Long orderId, Integer rating, String comments) {
	}

	public record ReviewView(Long id, String displayName, String productName, int rating, String comments,
			String businessReply, Instant createdAt) {
	}

	public record ReviewModeration(Boolean hidden, String reason) {
	}

	public record IssueInput(String status, String category, String priority, String internalNotes, String resolution) {
	}

	/** Lists active FAQs in display order. */
	@Transactional(readOnly = true)
	public List<Faq> listFaqs(boolean publicOnly) {
		return publicOnly ? faqs.findByPublishedTrueAndArchivedFalseOrderByDisplayOrderAscIdAsc()
				: faqs.findByArchivedFalseOrderByDisplayOrderAscIdAsc();
	}

	/** Creates or edits a FAQ using an explicit request. */
	@Transactional
	public Faq saveFaq(Long id, FaqInput i) {
		Faq f = id == null ? new Faq()
				: faqs.findById(id).filter(x -> !x.isArchived())
						.orElseThrow(() -> new IllegalArgumentException("FAQ not found."));
		f.setQuestion(required(i.question(), 300));
		f.setAnswer(required(i.answer(), 4000));
		f.setCategory(required(i.category(), 100));
		if (i.displayOrder() == null || i.displayOrder() < 0)
			throw new IllegalArgumentException("Display order must be nonnegative.");
		f.setDisplayOrder(i.displayOrder());
		f.setPublished(Boolean.TRUE.equals(i.published()));
		return faqs.save(f);
	}

	/** Archives a FAQ without deleting historical records. */
	@Transactional
	public void removeFaq(Long id) {
		Faq f = faqs.findById(id).orElseThrow(() -> new IllegalArgumentException("FAQ not found."));
		f.setArchived(true);
		f.setPublished(false);
		faqs.save(f);
	}

	/** Accepts a registered customer's inquiry. */
	@Transactional
	public CustomerInquiry submitInquiry(String email, InquiryInput i) {
		CustomerInquiry q = new CustomerInquiry();
		q.setCustomerId(customerId(email));
		q.setCategory(required(i.category(), 100));
		q.setSubject(required(i.subject(), 200));
		q.setMessage(required(i.message(), 4000));
		return inquiries.save(q);
	}

	/** Lists inquiries for the owner. */
	@Transactional(readOnly = true)
	public List<CustomerInquiry> ownerInquiries() {
		return inquiries.findAll();
	}

	/** Lists only inquiries belonging to the authenticated customer. */
	@Transactional(readOnly = true)
	public List<CustomerInquiry> customerInquiries(String email) {
		return inquiries.findByCustomerIdOrderByIdDesc(customerId(email));
	}

	/** Returns replies after checking ownership for customer calls. */
	@Transactional(readOnly = true)
	public List<InquiryReply> inquiryReplies(Long id, String email) {
		CustomerInquiry q = inquiry(id);
		if (email != null)
			checkOwner(q, email);
		return replies.findByInquiryIdOrderByIdAsc(id);
	}

	/** Updates the inquiry's assignment, priority and status. */
	@Transactional
	public CustomerInquiry updateInquiry(Long id, InquiryUpdate i) {
		CustomerInquiry q = inquiry(id);
		String status = required(i.status(), 30);
		if (!Set.of("New", "Assigned", "In Progress", "Awaiting Customer Response", "Resolved").contains(status))
			throw new IllegalArgumentException("Invalid inquiry status.");
		String priority = required(i.priority(), 20);
		if (!Set.of("Low", "Normal", "High", "Urgent").contains(priority))
			throw new IllegalArgumentException("Invalid priority.");
		if (i.assignedStaffId() != null)
			staff.findById(i.assignedStaffId()).filter(Staff::isActive)
					.orElseThrow(() -> new IllegalArgumentException("Active staff member not found."));
		if ("Assigned".equals(status) && i.assignedStaffId() == null)
			throw new IllegalArgumentException("An assigned inquiry needs a staff member.");
		q.setStatus(status);
		q.setPriority(priority);
		q.setAssignedStaffId(i.assignedStaffId());
		q.setResponseDeadline(i.responseDeadline());
		return inquiries.save(q);
	}

	/** Records a reply without claiming external notification delivery. */
	@Transactional
	public InquiryReply reply(Long id, String email, ReplyInput i) {
		CustomerInquiry q = inquiry(id);
		if (email != null)
			checkOwner(q, email);
		InquiryReply r = new InquiryReply();
		r.setInquiryId(id);
		r.setAuthorRole(email == null ? "OWNER" : "CUSTOMER");
		r.setMessage(required(i.message(), 4000));
		q.setStatus(email == null ? "Awaiting Customer Response" : "In Progress");
		inquiries.save(q);
		return replies.save(r);
	}

	/** Accepts one review per completed order owned by the customer. */
	@Transactional
	public ReviewView submitReview(String email, ReviewInput i) {
		if (i.orderId() == null || i.rating() == null || i.rating() < 1 || i.rating() > 5)
			throw new IllegalArgumentException("Order and rating from 1 to 5 are required.");
		Order o = orders.findByIdForUpdate(i.orderId()).orElseThrow(() -> new SecurityException("Order unavailable."));
		if (orders.findByIdAndCustomer_EmailIgnoreCase(i.orderId(), email).isEmpty())
			throw new SecurityException("Order unavailable.");
		if (!"Completed".equalsIgnoreCase(o.getStatus()))
			throw new IllegalArgumentException("Only completed orders may be reviewed.");
		if (reviews.existsByOrderId(i.orderId()))
			throw new IllegalArgumentException("This order already has a review.");
		Customer c = customers.findByEmailIgnoreCase(email)
				.orElseThrow(() -> new SecurityException("Account unavailable."));
		CustomerReview r = new CustomerReview();
		r.setOrderId(o.getId());
		r.setCustomerId(c.getId());
		r.setDisplayName(required(c.getFirstName(), 100));
		r.setProductName(required(o.getProductName(), 255));
		r.setRating(i.rating());
		r.setComments(required(i.comments(), 2000));
		return view(reviews.save(r));
	}

	/** Returns public reviews without internal notes or customer identifiers. */
	@Transactional(readOnly = true)
	public List<ReviewView> publicReviews() {
		return reviews.findByHiddenFalseOrderByIdDesc().stream().map(this::view).toList();
	}

	/** Returns the owner's complete review list. */
	@Transactional(readOnly = true)
	public List<CustomerReview> ownerReviews() {
		return reviews.findAll();
	}

	/** Records or replaces a public business response. */
	@Transactional
	public CustomerReview reviewReply(Long id, ReplyInput i) {
		CustomerReview r = review(id);
		r.setBusinessReply(required(i.message(), 2000));
		return reviews.save(r);
	}

	/** Removes a public business response. */
	@Transactional
	public CustomerReview removeReviewReply(Long id) {
		CustomerReview r = review(id);
		r.setBusinessReply(null);
		return reviews.save(r);
	}

	/** Hides or restores a review for a documented moderation reason. */
	@Transactional
	public CustomerReview moderate(Long id, ReviewModeration i) {
		CustomerReview r = review(id);
		if (i.hidden() == null)
			throw new IllegalArgumentException("Moderation action required.");
		String reason = required(i.reason(), 500);
		if (i.hidden() && !Set.of("Spam", "Abusive language", "Inappropriate content", "Private information",
				"Other policy violation").contains(reason))
			throw new IllegalArgumentException("Select an approved moderation reason. Rating alone is not a reason.");
		r.setHidden(i.hidden());
		r.setModerationReason(reason);
		return reviews.save(r);
	}

	/** Records private complaint investigation and resolution information. */
	@Transactional
	public CustomerReview issue(Long id, IssueInput i) {
		CustomerReview r = review(id);
		String status = required(i.status(), 40);
		if (!Set.of("Open", "Under Review", "Awaiting Customer Response", "In Progress", "Resolved").contains(status))
			throw new IllegalArgumentException("Invalid issue status.");
		String priority = required(i.priority(), 20);
		if (!Set.of("Low", "Normal", "High", "Urgent").contains(priority))
			throw new IllegalArgumentException("Invalid priority.");
		r.setIssueStatus(status);
		r.setIssueCategory(required(i.category(), 100));
		r.setPriority(priority);
		r.setInternalNotes(optional(i.internalNotes(), 4000));
		r.setResolution("Resolved".equals(status) ? required(i.resolution(), 2000) : optional(i.resolution(), 2000));
		r.setResolvedAt("Resolved".equals(status) ? Instant.now() : null);
		return reviews.save(r);
	}

	private ReviewView view(CustomerReview r) {
		return new ReviewView(r.getId(), r.getDisplayName(), r.getProductName(), r.getRating(), r.getComments(),
				r.getBusinessReply(), r.getCreatedAt());
	}

	private CustomerReview review(Long id) {
		return reviews.findById(id).orElseThrow(() -> new IllegalArgumentException("Review not found."));
	}

	private CustomerInquiry inquiry(Long id) {
		return inquiries.findById(id).orElseThrow(() -> new IllegalArgumentException("Inquiry not found."));
	}

	private Long customerId(String email) {
		return customers.findByEmailIgnoreCase(email).orElseThrow(() -> new SecurityException("Account unavailable."))
				.getId();
	}

	private void checkOwner(CustomerInquiry q, String email) {
		if (!q.getCustomerId().equals(customerId(email)))
			throw new SecurityException("Inquiry unavailable.");
	}

	private static String required(String s, int max) {
		if (s == null || s.isBlank() || s.trim().length() > max)
			throw new IllegalArgumentException("Required field missing or exceeds " + max + " characters.");
		return s.trim();
	}

	private static String optional(String s, int max) {
		if (s != null && s.length() > max)
			throw new IllegalArgumentException("Field exceeds " + max + " characters.");
		return s == null ? null : s.trim();
	}

	/** Lists only inquiries assigned to this authenticated active staff member. */
	@Transactional(readOnly = true)
	public List<CustomerInquiry> assignedInquiries(String email) {
		return inquiries.findByAssignedStaffIdOrderByIdDesc(activeStaffId(email));
	}

	/** Reads only an inquiry assigned to the authenticated active staff member. */
	@Transactional(readOnly = true)
	public List<InquiryReply> assignedReplies(Long id, String email) {
		checkAssignment(id, email);
		return replies.findByInquiryIdOrderByIdAsc(id);
	}

	/** Saves a reply by the assigned active staff member. */
	@Transactional
	public InquiryReply assignedReply(Long id, String email, ReplyInput input) {
		CustomerInquiry q = checkAssignment(id, email);
		InquiryReply r = new InquiryReply();
		r.setInquiryId(id);
		r.setAuthorRole("STAFF");
		r.setMessage(required(input.message(), 4000));
		q.setStatus("Awaiting Customer Response");
		inquiries.save(q);
		return replies.save(r);
	}

	private Long activeStaffId(String email) {
		return staff.findByEmailIgnoreCase(email).filter(Staff::isActive)
				.orElseThrow(() -> new SecurityException("Staff unavailable.")).getId();
	}

	private CustomerInquiry checkAssignment(Long id, String email) {
		CustomerInquiry q = inquiry(id);
		if (!java.util.Objects.equals(q.getAssignedStaffId(), activeStaffId(email)))
			throw new SecurityException("Inquiry unavailable.");
		return q;
	}

	/** Returns aggregate review counts without private information. */
	@Transactional(readOnly = true)
	public java.util.Map<String, Object> reviewSummary() {
		var list = reviews.findAll();
		var visible = list.stream().filter(r -> !r.isHidden()).toList();
		java.util.Map<String, Object> result = new java.util.LinkedHashMap<>();
		result.put("total", list.size());
		result.put("published", visible.size());
		result.put("averageRating", visible.stream().mapToInt(CustomerReview::getRating).average().orElse(0));
		java.util.Map<Integer, Long> distribution = new java.util.LinkedHashMap<>();
		for (int i = 1; i <= 5; i++) {
			final int rating = i;
			distribution.put(i, visible.stream().filter(r -> r.getRating() == rating).count());
		}
		result.put("ratingDistribution", distribution);
		result.put("unanswered",
				list.stream().filter(r -> r.getBusinessReply() == null || r.getBusinessReply().isBlank()).count());
		result.put("unresolvedIssues",
				list.stream().filter(r -> !Set.of("None", "Resolved").contains(r.getIssueStatus())).count());
		return result;
	}

	/** Returns FAQ publication and inquiry workflow counts. */
	@Transactional(readOnly = true)
	public java.util.Map<String, Object> supportSummary() {
		var f = listFaqs(false);
		var q = inquiries.findAll();
		java.util.Map<String, Object> result = new java.util.LinkedHashMap<>();
		result.put("totalFaqs", f.size());
		result.put("publishedFaqs", f.stream().filter(Faq::isPublished).count());
		result.put("draftFaqs", f.stream().filter(x -> !x.isPublished()).count());
		result.put("totalInquiries", q.size());
		for (String status : List.of("New", "Assigned", "In Progress", "Awaiting Customer Response", "Resolved"))
			result.put(status, q.stream().filter(x -> status.equals(x.getStatus())).count());
		return result;
	}

}
