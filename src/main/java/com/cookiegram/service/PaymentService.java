package com.cookiegram.service;

import lombok.RequiredArgsConstructor;
import com.cookiegram.model.Product;
import com.cookiegram.model.BusinessSettings;
import com.cookiegram.repository.ProductRepository;
import com.cookiegram.repository.BusinessSettingsRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import com.cookiegram.model.Order;
import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.param.checkout.SessionCreateParams;
import java.util.List;

import com.stripe.net.RequestOptions;
import com.stripe.model.Refund;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.checkout.SessionExpireParams;

/**
 * Handles CookieGram payment calculations and Stripe checkout operations.
 *
 * Calculates order totals, creates Stripe checkout sessions, retrieves Stripe
 * sessions, and verifies payment status.
 */
@Service
@RequiredArgsConstructor
public class PaymentService {

	private final ProductRepository productRepository;
	private final BusinessSettingsRepository businessSettingsRepository;
	private final ProductIngredientService productIngredientService;
	private final PromotionService promotionService;

	@Value("${stripe.secret-key:}")
	private String stripeSecretKey;

	@Value("${app.base-url:http://localhost:8080}")
	private String appBaseUrl;

	/**
	 * Calculates the subtotal, delivery fee, HST, and final total for an order.
	 *
	 * @param order order whose pricing information will be calculated
	 * @throws IllegalArgumentException if the order quantity is invalid
	 */

	public void calculateTotals(Order order) { calculateTotals(order,12); }

    /** Prices a separately approved bulk order using the same tax and promotion rules. */
    void calculateBulkTotals(Order order) { calculateTotals(order,1000); }

    private void calculateTotals(Order order,int maxQuantity) {

		if (order.getQuantity() < 1 || order.getQuantity() > maxQuantity) {

			throw new IllegalArgumentException("Quantity must be between 1 and " + maxQuantity + ".");
		}

		List<Product> products = productRepository.findByArchivedFalse();

		if (products == null || products.isEmpty()) {
		    throw new IllegalStateException(
		        "No active product is configured."
		    );
		}

		Product product;
    if (order.getProductName() != null && !order.getProductName().isBlank()) {
        product = products.stream().filter(p -> order.getProductName().equalsIgnoreCase(p.getName()))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Selected product is unavailable."));
    } else if (products.size() == 1) {
        product = products.get(0);
    } else {
        product = products.stream().filter(p -> "Chocolate Chip Cookie Pizza".equalsIgnoreCase(p.getName()))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Select a product before checkout."));
    }

		// Validate manual and inventory-based product availability.
		if (!productIngredientService.isProductOrderable(
		        product.getId(), order.getQuantity())) {

		    throw new IllegalArgumentException(
		            "This product is currently unavailable "
		            + "or has insufficient inventory.");
		}

		List<BusinessSettings> allSettings =
		        businessSettingsRepository.findAll();

		if (allSettings.size() != 1) {
		    throw new IllegalStateException(
		        "Business settings are missing or incorrectly configured."
		    );
		}

		BusinessSettings settings = allSettings.get(0);

		// Calculate the best available promotional price.
		PromotionService.PriceDetails pricing =
		        promotionService.calculatePromotionalPrice(
		                product.getId());

		BigDecimal cookiePrice = pricing.finalPrice();

		// Preserve the applied promotion in order history.
		order.setOriginalUnitPrice(pricing.originalPrice());
		order.setDiscountPerUnit(pricing.discountAmount());
		order.setAppliedPromotionId(pricing.promotionId());
		order.setAppliedPromotionName(pricing.promotionName());
		BigDecimal configuredDeliveryFee = settings.getDeliveryFee();
		BigDecimal hstRate = settings.getHstRate();

		BigDecimal subtotal = cookiePrice.multiply(BigDecimal.valueOf(order.getQuantity())).setScale(2,
				RoundingMode.HALF_UP);

		BigDecimal deliveryFee = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

		if ("GTA Delivery".equalsIgnoreCase(order.getOrderMethod())) {

			deliveryFee = configuredDeliveryFee;
		}

		BigDecimal taxableAmount = subtotal.add(deliveryFee);

		BigDecimal hst = taxableAmount.multiply(hstRate).setScale(2, RoundingMode.HALF_UP);

		BigDecimal total = taxableAmount.add(hst).setScale(2, RoundingMode.HALF_UP);

		order.setUnitPrice(cookiePrice);
		order.setProductName(product.getName());
		order.setSubtotal(subtotal);
		order.setDeliveryFee(deliveryFee);
		order.setHstAmount(hst);
		order.setTotalAmount(total);
	}

	/**
	 * Creates a Stripe checkout session for a saved order.
	 *
	 * @param order saved order requiring online payment
	 * @return created Stripe checkout session
	 * @throws StripeException if Stripe cannot create the session
	 * @throws IllegalStateException if the Stripe key is not configured
	 * @throws IllegalArgumentException if the order has not been saved
	 */
	public Session createCheckoutSession(Order order) throws StripeException {

		if (stripeSecretKey == null || stripeSecretKey.isBlank()) {

			throw new IllegalStateException("Stripe Test Mode key is not configured.");
		}

		if (order.getId() == null || order.getOrderNumber() == null) {

			throw new IllegalArgumentException("Order must be saved before starting payment.");
		}

		// Use the saved order total calculated before inventory reservation.
		// Do not recalculate availability after stock has been reserved.

		Stripe.apiKey = stripeSecretKey;
		
		if (order.getTotalAmount() == null
		        || order.getTotalAmount()
		                .compareTo(BigDecimal.ZERO) <= 0) {

		    throw new IllegalArgumentException(
		            "Zero-dollar orders require separate processing.");
		}

		long totalInCents = order.getTotalAmount().movePointRight(2).longValueExact();

		SessionCreateParams.LineItem.PriceData.ProductData productData = SessionCreateParams.LineItem.PriceData.ProductData
				.builder().setName("CookieGram Order " + order.getOrderNumber()).build();

		SessionCreateParams.LineItem.PriceData priceData = SessionCreateParams.LineItem.PriceData.builder()
				.setCurrency("cad").setUnitAmount(totalInCents).setProductData(productData).build();

		SessionCreateParams.LineItem lineItem = SessionCreateParams.LineItem.builder().setQuantity(1L)
				.setPriceData(priceData).build();

		SessionCreateParams params = SessionCreateParams.builder().setMode(SessionCreateParams.Mode.PAYMENT)
				.addAllowedPaymentMethodType(SessionCreateParams.AllowedPaymentMethodType.CARD)

				.setCustomerEmail(order.getEmail())
				.setSuccessUrl(appBaseUrl + "/payment/success" + "?session_id={CHECKOUT_SESSION_ID}")
				.setCancelUrl(appBaseUrl + "/payment/cancel" + "?orderNumber=" + order.getOrderNumber())
				.putMetadata("orderId", String.valueOf(order.getId()))
				.putMetadata("orderNumber", order.getOrderNumber()).addLineItem(lineItem).build();

		// Prevent duplicate Stripe checkout sessions for the same order.
		RequestOptions requestOptions = RequestOptions.builder()
		        .setIdempotencyKey(
		                "cookiegram-checkout-" + order.getId())
		        .build();

		return Session.create(params, requestOptions);
	}

	/**
	 * Retrieves an existing Stripe checkout session.
	 *
	 * @param sessionId Stripe checkout session identifier
	 * @return matching Stripe session
	 * @throws StripeException       if Stripe cannot retrieve the session
	 * @throws IllegalStateException if the Stripe key is not configured
	 */
	public Session retrieveSession(String sessionId) throws StripeException {

		if (stripeSecretKey == null || stripeSecretKey.isBlank()) {

			throw new IllegalStateException("Stripe Test Mode key is not configured.");
		}

		Stripe.apiKey = stripeSecretKey;

		return Session.retrieve(sessionId);
	}

	/**
	 * Checks whether a Stripe checkout session has been paid successfully.
	 *
	 * @param session Stripe checkout session
	 * @return true when the payment status is paid; otherwise false
	 */
	public boolean isPaymentSuccessful(Session session) {

		return session != null && "paid".equalsIgnoreCase(session.getPaymentStatus());
	}
	
	/**
	 * Expires an open Stripe checkout session.
	 *
	 * Prevents customers from completing payment after
	 * an eligible order cancellation.
	 *
	 * @param sessionId Stripe checkout session identifier
	 * @return verified checkout session
	 * @throws StripeException if Stripe verification fails
	 */
	public Session expireCheckoutSession(String sessionId)
	        throws StripeException {
	
	    Session session = retrieveSession(sessionId);
	
	    if ("open".equalsIgnoreCase(session.getStatus())) {
	
	        session = session.expire(
	                SessionExpireParams.builder().build());
	    }
	
	    return session;
	}
	
	/**
	 * Determines the amount collected through a verified
	 * Stripe checkout session.
	 *
	 * @param session verified Stripe checkout session
	 * @return amount collected in Canadian dollars
	 * @throws IllegalArgumentException if payment is invalid
	 */
	public BigDecimal getVerifiedPaidAmount(Session session) {
	
	    if (!isPaymentSuccessful(session)
	            || !"cad".equalsIgnoreCase(session.getCurrency())
	            || session.getAmountTotal() == null) {
	
	        throw new IllegalArgumentException(
	                "Verified payment information is unavailable.");
	    }
	
	    return BigDecimal.valueOf(
	            session.getAmountTotal(), 2);
	}
	
	/**
	 * Initiates a refund against the original Stripe payment.
	 *
	 * Uses a stable idempotency key to prevent duplicate
	 * refund requests during supported retries.
	 *
	 * @param order cancelled customer order
	 * @return Stripe refund information
	 * @throws StripeException if refund processing fails
	 * @author Harleen Kaur
	 */
	public Refund createCancellationRefund(Order order)
	        throws StripeException {
	
	    if (order.getId() == null
	            || !"Cancelled".equalsIgnoreCase(order.getStatus())
	            || order.getRefundAmount() == null
	            || order.getRefundAmount().signum() <= 0) {
	
	        throw new IllegalArgumentException(
	                "Invalid refund request.");
	    }
	
	    // Verify the original payment.
	    Session session = retrieveSession(
	            order.getStripeSessionId());
	
	    BigDecimal paidAmount = getVerifiedPaidAmount(session);
	
	    if (session.getPaymentIntent() == null
	            || session.getPaymentIntent().isBlank()
	            || session.getMetadata() == null
	            || !String.valueOf(order.getId()).equals(
	                    session.getMetadata().get("orderId"))) {
	
	        throw new IllegalStateException(
	                "Original payment could not be verified.");
	    }
	
	    if (order.getRefundAmount().compareTo(paidAmount) != 0) {
	
	        throw new IllegalArgumentException(
	                "Cancellation refund must match "
	                + "the original amount paid.");
	    }
	
	    long refundInCents = order.getRefundAmount()
	            .movePointRight(2).longValueExact();
	
	    RefundCreateParams params =
	            RefundCreateParams.builder()
	                .setPaymentIntent(session.getPaymentIntent())
	                .setAmount(refundInCents)
	                .setReason(
	                    RefundCreateParams.Reason.REQUESTED_BY_CUSTOMER)
	                .putMetadata("orderId",
	                    String.valueOf(order.getId()))
	                .build();
	
	    RequestOptions options = RequestOptions.builder()
	            .setIdempotencyKey(
	                    "cookiegram-cancellation-refund-"
	                    + order.getId())
	            .build();
	
	    return Refund.create(params, options);
	}
	
	/**
	 * Retrieves the actual processing status of a refund.
	 *
	 * @param refundId Stripe refund identifier
	 * @return current Stripe refund information
	 * @throws StripeException if Stripe verification fails
	 */
	public Refund retrieveRefund(String refundId)
	        throws StripeException {
	
	    if (stripeSecretKey == null
	            || stripeSecretKey.isBlank()) {
	
	        throw new IllegalStateException(
	                "Stripe key is not configured.");
	    }
	
	    Stripe.apiKey = stripeSecretKey;
	
	    return Refund.retrieve(refundId);
	}
	
	/**
	 * Converts Stripe refund statuses into CookieGram
	 * refund status values.
	 *
	 * @param refund Stripe refund information
	 * @return corresponding CookieGram refund status
	 */
	public String mapRefundStatus(Refund refund) {
	
	    if (refund == null || refund.getStatus() == null) {
	        return "Pending";
	    }
	
	    return switch (refund.getStatus()) {
	
	        case "succeeded" -> "Refunded";
	
	        case "pending", "requires_action" -> "Processing";
	
	        case "failed", "canceled" -> "Failed";
	
	        default -> "Pending";
	    };
	}



/** Checks that a provider session belongs to the saved order before updating its status. */
public void validateSessionForOrder(Order order,Session session) {
    if(session==null || session.getMetadata()==null || !String.valueOf(order.getId()).equals(session.getMetadata().get("orderId"))
        || !"cad".equalsIgnoreCase(session.getCurrency()) || session.getAmountTotal()==null || order.getTotalAmount()==null
        || BigDecimal.valueOf(session.getAmountTotal(),2).compareTo(order.getTotalAmount())!=0)
        throw new IllegalStateException("Stripe session does not match the saved order and amount.");
}
private com.stripe.StripeClient accountClient() {
    if(stripeSecretKey==null||stripeSecretKey.isBlank())throw new IllegalStateException("Stripe is not configured.");
    return new com.stripe.StripeClient(stripeSecretKey);
}
/** Reads verified provider balances without exposing raw account or bank information. Amounts are in minor currency units. */
public java.util.Map<String,Object> getStripeBalance() throws StripeException {
    var balance=accountClient().v1().balance().retrieve(com.stripe.param.BalanceRetrieveParams.builder().build());
    java.util.Map<String,Object> result=new java.util.LinkedHashMap<>();
    result.put("liveMode",balance.getLivemode());
    result.put("available",balance.getAvailable().stream().map(v->java.util.Map.of("currency",v.getCurrency(),"amountMinor",v.getAmount())).toList());
    result.put("pending",balance.getPending().stream().map(v->java.util.Map.of("currency",v.getCurrency(),"amountMinor",v.getAmount())).toList());
    return result;
}
/** Reads a limited page of payouts, excluding bank identifiers. No payout is created or changed. */
public java.util.Map<String,Object> getStripePayouts(String after) throws StripeException {
    var builder=com.stripe.param.PayoutListParams.builder().setLimit(25L);
    if(after!=null&&!after.isBlank())builder.setStartingAfter(after);
    var page=accountClient().v1().payouts().list(builder.build());
    java.util.List<java.util.Map<String,Object>> items=page.getData().stream().map(p->{
        java.util.Map<String,Object> m=new java.util.LinkedHashMap<>();m.put("id",p.getId());m.put("amountMinor",p.getAmount());m.put("currency",p.getCurrency());m.put("status",p.getStatus());m.put("arrivalDate",p.getArrivalDate());m.put("created",p.getCreated());m.put("method",p.getMethod());return m;
    }).toList();
    return java.util.Map.of("payouts",items,"hasMore",Boolean.TRUE.equals(page.getHasMore()));
}



/** Reprices an unpaid pickup order using its original agreed unit price and configured HST. */
void repriceUnpaidPickup(Order order) {
    if(!"Pickup".equalsIgnoreCase(order.getOrderMethod())||!"Pay at Pickup".equalsIgnoreCase(order.getPaymentMethod())||!"Payment Pending".equalsIgnoreCase(order.getPaymentStatus())||order.getUnitPrice()==null||order.getUnitPrice().signum()<0)throw new IllegalArgumentException("Order requires separate payment processing.");
    var settings=businessSettingsRepository.findAll();if(settings.size()!=1)throw new IllegalStateException("Business settings unavailable.");
    BigDecimal subtotal=order.getUnitPrice().multiply(BigDecimal.valueOf(order.getQuantity())).setScale(2,RoundingMode.HALF_UP);
    BigDecimal hst=subtotal.multiply(settings.get(0).getHstRate()).setScale(2,RoundingMode.HALF_UP);
    order.setSubtotal(subtotal);order.setDeliveryFee(BigDecimal.ZERO.setScale(2));order.setHstAmount(hst);order.setTotalAmount(subtotal.add(hst));
}

}
