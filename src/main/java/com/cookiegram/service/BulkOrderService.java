package com.cookiegram.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import com.cookiegram.model.BulkOrderRequest;
import com.cookiegram.repository.*;

/**
 * Records and reviews bulk requests before any inventory commitment. 
 */
@Service
@RequiredArgsConstructor
public class BulkOrderService {
	private final BulkOrderRequestRepository requests;
	private final CustomerRepository customers;
	private final ProductRepository products;
	private final BusinessSettingsService settings;
	private final ProductIngredientService ingredients;
	private final OrderService orderService;

	public record BulkInput(Long productId, Integer quantity, String occasion, String requirements,
			LocalDate requiredDate, String requiredTime, String orderMethod) {
	}

	public record ReviewInput(String status, String ownerNotes) {
	}

	public record CustomerBulkView(Long id, Long productId, int quantity, String occasion, String requirements,
			LocalDate requiredDate, String requiredTime, String orderMethod, String status, Long linkedOrderId) {
	}

	/** Restricts bulk requests to customer-visible information. */
	public CustomerBulkView customerView(BulkOrderRequest r) {
		return new CustomerBulkView(r.getId(), r.getProductId(), r.getQuantity(), r.getOccasion(), r.getRequirements(),
				r.getRequiredDate(), r.getRequiredTime(), r.getOrderMethod(), r.getStatus(), r.getLinkedOrderId());
	}

	public record Availability(boolean productAndStockAvailable, boolean scheduleAvailable) {
	}

	/** Submits a bulk request; this is not a confirmed order or payment. */
	@Transactional
	public BulkOrderRequest submit(String email, BulkInput i) {
		if (i.productId() == null || i.quantity() == null || i.quantity() <= 12 || i.quantity() > 1000)
			throw new IllegalArgumentException("Bulk quantity must be between 13 and 1000.");
		products.findByIdAndArchivedFalse(i.productId())
				.orElseThrow(() -> new IllegalArgumentException("Product unavailable."));
		if (!Set.of("Pickup", "GTA Delivery").contains(i.orderMethod() == null ? "" : i.orderMethod()))
			throw new IllegalArgumentException("Invalid fulfilment method.");
		LocalTime time = parseTime(i.requiredTime());
		if (i.requiredDate() == null || ZonedDateTime.of(i.requiredDate(), time, ZoneId.of("America/Toronto"))
				.isBefore(ZonedDateTime.now(ZoneId.of("America/Toronto")).plusHours(24)))
			throw new IllegalArgumentException("Select a future date with at least 24 hours notice.");
		settings.validateNewOrder(i.requiredDate(), time);
		BulkOrderRequest r = new BulkOrderRequest();
		r.setCustomerId(customerId(email));
		r.setProductId(i.productId());
		r.setQuantity(i.quantity());
		r.setOccasion(required(i.occasion(), 150));
		r.setRequirements(required(i.requirements(), 4000));
		r.setRequiredDate(i.requiredDate());
		r.setRequiredTime(time.toString());
		r.setOrderMethod(i.orderMethod());
		return requests.save(r);
	}

	@Transactional(readOnly = true)
	public List<BulkOrderRequest> list() {
		return requests.findAll();
	}

	@Transactional(readOnly = true)
	public List<BulkOrderRequest> customerList(String email) {
		return requests.findByCustomerIdOrderByIdDesc(customerId(email));
	}

	@Transactional(readOnly = true)
	public Availability availability(Long id) {
		BulkOrderRequest r = find(id);
		return new Availability(ingredients.isProductOrderable(r.getProductId(), r.getQuantity()),
				settings.isFulfilmentAvailable(r.getRequiredDate(), parseTime(r.getRequiredTime())));
	}

	/** Records a review decision without claiming confirmation or payment. */
	@Transactional
	public BulkOrderRequest review(Long id, ReviewInput i) {
		BulkOrderRequest r = requests.findByIdForUpdate(id)
				.orElseThrow(() -> new IllegalArgumentException("Bulk request not found."));
		if (r.getLinkedOrderId() != null || Set.of("Declined", "Cancelled").contains(r.getStatus()))
			throw new IllegalArgumentException("Request is closed.");
		if (i.status() == null || !Set.of("Pending", "Under Review", "Adjustments Requested", "Declined", "Cancelled")
				.contains(i.status()))
			throw new IllegalArgumentException(
					"Only review statuses are supported until payment and inventory confirmation are integrated.");
		r.setStatus(i.status());
		r.setOwnerNotes(required(i.ownerNotes(), 2000));
		return requests.save(r);
	}

	private BulkOrderRequest find(Long id) {
		return requests.findById(id).orElseThrow(() -> new IllegalArgumentException("Bulk request not found."));
	}

	private Long customerId(String email) {
		return customers.findByEmailIgnoreCase(email).orElseThrow(() -> new SecurityException("Account unavailable."))
				.getId();
	}

	private static LocalTime parseTime(String s) {
		try {
			return LocalTime.parse(s);
		} catch (RuntimeException e) {
			throw new IllegalArgumentException("Invalid fulfilment time.");
		}
	}

	private static String required(String s, int max) {
		if (s == null || s.isBlank() || s.trim().length() > max)
			throw new IllegalArgumentException("Required field missing or too long.");
		return s.trim();
	}

	public record ConfirmInput(String icingColor, String cookieMessage, String phone, String ownerNotes) {
	}

	/**
	 * Confirms a reviewed pickup request and allocates stock using the normal order
	 * service.
	 */
	@Transactional
	public BulkOrderRequest confirmPickup(Long id, ConfirmInput input) {
		BulkOrderRequest r = requests.findByIdForUpdate(id)
				.orElseThrow(() -> new IllegalArgumentException("Bulk request not found."));
		if (r.getLinkedOrderId() != null)
			return r;
		if (!Set.of("Pending", "Under Review").contains(r.getStatus()) || !"Pickup".equals(r.getOrderMethod()))
			throw new IllegalArgumentException("Only reviewed bulk pickup requests can be confirmed here.");
		var c = customers.findById(r.getCustomerId())
				.orElseThrow(() -> new IllegalArgumentException("Customer unavailable."));
		var p = products.findByIdAndArchivedFalse(r.getProductId())
				.orElseThrow(() -> new IllegalArgumentException("Product unavailable."));
		com.cookiegram.model.Order o = new com.cookiegram.model.Order();
		o.setCustomer(c);
		o.setFirstName(c.getFirstName());
		o.setLastName(c.getLastName());
		o.setEmail(c.getEmail());
		o.setPhone(input.phone());
		o.setProductName(p.getName());
		o.setQuantity(r.getQuantity());
		o.setIcingColor(input.icingColor());
		o.setCookieMessage(input.cookieMessage());
		o.setOrderMethod("Pickup");
		o.setRequiredDate(r.getRequiredDate());
		o.setRequiredTime(r.getRequiredTime());
		o = orderService.createApprovedBulkPickupOrder(o, "bulk-request-" + id);
		r.setLinkedOrderId(o.getId());
		r.setStatus("Confirmed");
		r.setOwnerNotes(required(input.ownerNotes(), 2000));
		return requests.save(r);
	}

	/** Reads the linked order's real status, not an independent copy. */
	@Transactional(readOnly = true)
	public java.util.Map<String, Object> linkedStatus(Long id) {
		BulkOrderRequest r = find(id);
		java.util.Map<String, Object> result = new java.util.LinkedHashMap<>();
		result.put("requestStatus", r.getStatus());
		result.put("linkedOrderId", r.getLinkedOrderId());
		if (r.getLinkedOrderId() != null)
			orderService.getOrderById(r.getLinkedOrderId()).ifPresent(o -> {
				result.put("orderStatus", o.getStatus());
				result.put("paymentStatus", o.getPaymentStatus());
				result.put("totalAmount", o.getTotalAmount());
			});
		return result;
	}

}
