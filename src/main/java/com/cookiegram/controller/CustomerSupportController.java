package com.cookiegram.controller;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import lombok.RequiredArgsConstructor;
import com.cookiegram.model.*;
import com.cookiegram.service.CustomerSupportService;
import com.cookiegram.service.CustomerSupportService.*;

/** Owner and customer support APIs.*/
@Controller
@RequiredArgsConstructor
public class CustomerSupportController {
	private final CustomerSupportService service;

	@GetMapping("/owner/faqs")
	public String faqPage() {
		return "owner-faqs";
	}

	@GetMapping("/owner/customer-reviews")
	public String reviewPage() {
		return "owner-customer-reviews";
	}

	@GetMapping("/api/faqs")
	@ResponseBody
	public List<Faq> publicFaqs() {
		return service.listFaqs(true);
	}

	@GetMapping("/owner/api/faqs")
	@ResponseBody
	public List<Faq> faqs() {
		return service.listFaqs(false);
	}

	@PostMapping("/owner/api/faqs")
	@ResponseBody
	public ResponseEntity<Faq> add(@RequestBody FaqInput i) {
		return ResponseEntity.status(201).body(service.saveFaq(null, i));
	}

	@PutMapping("/owner/api/faqs/{id}")
	@ResponseBody
	public Faq edit(@PathVariable Long id, @RequestBody FaqInput i) {
		return service.saveFaq(id, i);
	}

	@DeleteMapping("/owner/api/faqs/{id}")
	@ResponseBody
	public ResponseEntity<Void> remove(@PathVariable Long id) {
		service.removeFaq(id);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/owner/api/inquiries")
	@ResponseBody
	public List<CustomerInquiry> ownerInquiries() {
		return service.ownerInquiries();
	}

	@PatchMapping("/owner/api/inquiries/{id}")
	@ResponseBody
	public CustomerInquiry update(@PathVariable Long id, @RequestBody InquiryUpdate i) {
		return service.updateInquiry(id, i);
	}

	@GetMapping("/owner/api/inquiries/{id}/replies")
	@ResponseBody
	public List<InquiryReply> ownerReplies(@PathVariable Long id) {
		return service.inquiryReplies(id, null);
	}

	@PostMapping("/owner/api/inquiries/{id}/replies")
	@ResponseBody
	public InquiryReply ownerReply(@PathVariable Long id, @RequestBody ReplyInput i) {
		return service.reply(id, null, i);
	}

	@GetMapping("/customer/api/inquiries")
	@ResponseBody
	public List<CustomerInquiry> customerInquiries(Principal p) {
		return service.customerInquiries(p.getName());
	}

	@PostMapping("/customer/api/inquiries")
	@ResponseBody
	public ResponseEntity<CustomerInquiry> submitInquiry(Principal p, @RequestBody InquiryInput i) {
		return ResponseEntity.status(201).body(service.submitInquiry(p.getName(), i));
	}

	@GetMapping("/customer/api/inquiries/{id}/replies")
	@ResponseBody
	public List<InquiryReply> customerReplies(Principal p, @PathVariable Long id) {
		return service.inquiryReplies(id, p.getName());
	}

	@PostMapping("/customer/api/inquiries/{id}/replies")
	@ResponseBody
	public InquiryReply customerReply(Principal p, @PathVariable Long id, @RequestBody ReplyInput i) {
		return service.reply(id, p.getName(), i);
	}

	@GetMapping("/api/reviews")
	@ResponseBody
	public List<ReviewView> publicReviews() {
		return service.publicReviews();
	}

	@PostMapping("/customer/api/reviews")
	@ResponseBody
	public ResponseEntity<ReviewView> submitReview(Principal p, @RequestBody ReviewInput i) {
		return ResponseEntity.status(201).body(service.submitReview(p.getName(), i));
	}

	@GetMapping("/owner/api/reviews")
	@ResponseBody
	public List<CustomerReview> ownerReviews() {
		return service.ownerReviews();
	}

	@PutMapping("/owner/api/reviews/{id}/reply")
	@ResponseBody
	public CustomerReview reviewReply(@PathVariable Long id, @RequestBody ReplyInput i) {
		return service.reviewReply(id, i);
	}

	@DeleteMapping("/owner/api/reviews/{id}/reply")
	@ResponseBody
	public CustomerReview removeReviewReply(@PathVariable Long id) {
		return service.removeReviewReply(id);
	}

	@PatchMapping("/owner/api/reviews/{id}/moderation")
	@ResponseBody
	public CustomerReview moderate(@PathVariable Long id, @RequestBody ReviewModeration i) {
		return service.moderate(id, i);
	}

	@PatchMapping("/owner/api/reviews/{id}/issue")
	@ResponseBody
	public CustomerReview issue(@PathVariable Long id, @RequestBody IssueInput i) {
		return service.issue(id, i);
	}

	@ExceptionHandler(IllegalArgumentException.class)
	@ResponseBody
	public ResponseEntity<Map<String, String>> invalid(IllegalArgumentException e) {
		return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
	}

	@ExceptionHandler(SecurityException.class)
	@ResponseBody
	public ResponseEntity<Map<String, String>> forbidden(SecurityException e) {
		return ResponseEntity.status(403).body(Map.of("message", e.getMessage()));
	}

	@GetMapping("/staff/api/inquiries")
	@ResponseBody
	public List<CustomerInquiry> assigned(Principal p) {
		return service.assignedInquiries(p.getName());
	}

	@GetMapping("/staff/api/inquiries/{id}/replies")
	@ResponseBody
	public List<InquiryReply> assignedReplies(@PathVariable Long id, Principal p) {
		return service.assignedReplies(id, p.getName());
	}

	@PostMapping("/staff/api/inquiries/{id}/replies")
	@ResponseBody
	public InquiryReply assignedReply(@PathVariable Long id, Principal p, @RequestBody ReplyInput i) {
		return service.assignedReply(id, p.getName(), i);
	}

	@GetMapping("/owner/api/reviews/summary")
	@ResponseBody
	public Map<String, Object> reviewSummary() {
		return service.reviewSummary();
	}

	@GetMapping("/owner/api/support/summary")
	@ResponseBody
	public Map<String, Object> supportSummary() {
		return service.supportSummary();
	}
	
	/**
	 * Displays the customer review submission page.
	 *
	 * @return review template
	 */
	@GetMapping("/write-review")
	public String writeReviewPage() {

	    return "write-review";
	}

	/**
	 * Displays the customer's review history page.
	 *
	 * @return review history template
	 */
	@GetMapping("/my-reviews")
	public String myReviewsPage() {

	    return "my-reviews";
	}

	/**
	 * Displays the customer inquiry submission page.
	 *
	 * @return inquiry template
	 */
	@GetMapping("/ask-question")
	public String askQuestionPage() {

	    return "ask-question";
	}

	/**
	 * Displays the customer inquiry tracking page.
	 *
	 * @return tracking template
	 */
	@GetMapping("/track-inquiry")
	public String trackInquiryPage() {

	    return "track-inquiry";
	}

	/**
	 * Retrieves orders eligible for customer reviews.
	 *
	 * @param p authenticated customer
	 * @return eligible orders
	 */
	@GetMapping("/customer/api/reviews/eligible-orders")
	@ResponseBody
	public List<EligibleReviewOrder> eligibleReviewOrders(
	        Principal p) {

	    return service.eligibleReviewOrders(p.getName());
	}

	/**
	 * Retrieves the authenticated customer's reviews.
	 *
	 * @param p authenticated customer
	 * @return customer review history
	 */
	@GetMapping("/customer/api/reviews")
	@ResponseBody
	public List<OwnReviewView> customerReviews(
	        Principal p) {

	    return service.customerReviews(p.getName());
	}

	/**
	 * Updates a review owned by the authenticated customer.
	 *
	 * @param p authenticated customer
	 * @param id review identifier
	 * @param input updated review
	 * @return saved review
	 */
	@PutMapping("/customer/api/reviews/{id}")
	@ResponseBody
	public OwnReviewView editCustomerReview(
	        Principal p,
	        @PathVariable Long id,
	        @RequestBody ReviewEditInput input) {

	    return service.editCustomerReview(
	            p.getName(), id, input);
	}

	/**
	 * Withdraws a review owned by the authenticated customer.
	 *
	 * @param p authenticated customer
	 * @param id review identifier
	 * @return successful removal response
	 */
	@DeleteMapping("/customer/api/reviews/{id}")
	@ResponseBody
	public ResponseEntity<Void> removeCustomerReview(
	        Principal p,
	        @PathVariable Long id) {

	    service.removeCustomerReview(
	            p.getName(), id);

	    return ResponseEntity.noContent().build();
	}

	/**
	 * Retrieves details of an authenticated customer's inquiry.
	 *
	 * @param p authenticated customer
	 * @param id inquiry identifier
	 * @return inquiry details
	 */
	@GetMapping("/customer/api/inquiries/{id}")
	@ResponseBody
	public CustomerInquiry customerInquiry(
	        Principal p,
	        @PathVariable Long id) {

	    return service.customerInquiry(
	            p.getName(), id);
	}

	/**
	 * Resolves or reopens an inquiry belonging to
	 * the authenticated customer.
	 *
	 * @param p authenticated customer
	 * @param id inquiry identifier
	 * @param input requested status
	 * @return updated inquiry
	 */
	@PatchMapping("/customer/api/inquiries/{id}/status")
	@ResponseBody
	public CustomerInquiry customerInquiryStatus(
	        Principal p,
	        @PathVariable Long id,
	        @RequestBody CustomerInquiryStatusInput input) {

	    return service.customerInquiryStatus(
	            p.getName(), id, input);
	}

}
