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

import java.util.Map;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.time.Instant;

import com.stripe.model.Account;
import com.stripe.model.BankAccount;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Charge;
import com.stripe.param.RefundListParams;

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
     * Resolves the requested product. IDs are authoritative; name-only
     * requests remain compatible with legacy single-product clients.
     * Never silently select a default when several products exist.
     *
     * @param order submitted order
     * @return active product selected for this order
     */
    Product resolveCheckoutProduct(Order order) {
        if (order.getProductId() != null) {
            return productRepository.findByIdAndArchivedFalse(order.getProductId())
                    .orElseThrow(() -> new IllegalArgumentException("Selected product is unavailable."));
        }
        List<Product> active = productRepository.findByArchivedFalse();
        if (order.getProductName() != null && !order.getProductName().isBlank()) {
            active = active.stream()
                    .filter(p -> order.getProductName().equalsIgnoreCase(p.getName()))
                    .toList();
        }
        if (active.size() != 1) {
            throw new IllegalArgumentException("Select an available product before checkout.");
        }
        return active.get(0);
    }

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

        Product product = resolveCheckoutProduct(order);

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
		
		if ("Online Card".equalsIgnoreCase(order.getPaymentMethod())
		        && !settings.isOnlineCardEnabled()) {

		    throw new IllegalArgumentException(
		            "Online card payments are currently unavailable.");
		}

		if ("Pay at Pickup".equalsIgnoreCase(order.getPaymentMethod())
		        && !settings.isPayAtPickupEnabled()) {

		    throw new IllegalArgumentException(
		            "Payment at pickup is currently unavailable.");
		}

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
		order.setProductId(product.getId());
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

        return createCheckoutSession(
                order, "cookiegram-checkout-" + order.getId());
    }

    public Session createCheckoutSession(
            Order order,
            String idempotencyKey) throws StripeException {

		if (stripeSecretKey == null || stripeSecretKey.isBlank()) {

			throw new IllegalStateException("Stripe Test Mode key is not configured.");
		}
		
		// Verify online payment availability before checkout.
		if (!Boolean.TRUE.equals(
		        getAcceptedPaymentMethods().get("onlineCardAvailable"))) {

		    throw new IllegalStateException(
		            "Stripe payments are currently unavailable.");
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
				.setCancelUrl(
				        appBaseUrl + "/payment/cancel?orderNumber="
				        + order.getOrderNumber()
				        + (Boolean.TRUE.equals(order.getPickupOnlinePaymentPending())
				                ? "&changedOrder=true" : ""))
				.putMetadata("orderId", String.valueOf(order.getId()))
				.putMetadata("orderNumber", order.getOrderNumber()).addLineItem(lineItem).build();

		// Prevent duplicate Stripe checkout sessions for the same order.
		RequestOptions requestOptions = RequestOptions.builder()
				.setIdempotencyKey(idempotencyKey)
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

/**
 * Retrieves the Stripe account associated with the
 * configured server-side credentials.
 *
 * @return verified Stripe account
 * @throws StripeException if account retrieval fails
 */
private Account verifiedStripeAccount()
        throws StripeException {

    if (stripeSecretKey == null
            || stripeSecretKey.isBlank()) {

        throw new IllegalStateException(
                "Stripe is not configured.");
    }

    return Account.retrieve(
            RequestOptions.builder()
                    .setApiKey(stripeSecretKey)
                    .build());
}

/**
 * Retrieves account eligibility and masked payout details.
 *
 * @return restricted Stripe account information
 * @throws StripeException if verification fails
 * @author Harleen Kaur
 */
public Map<String, Object> getStripeAccountInfo()
        throws StripeException {

    Account account = verifiedStripeAccount();

    Map<String, Object> result = new LinkedHashMap<>();

    result.put("connected", true);
    result.put("accountId", account.getId());
    result.put("country", account.getCountry());
    result.put("currency", account.getDefaultCurrency());
    result.put("chargesEnabled", account.getChargesEnabled());
    result.put("payoutsEnabled", account.getPayoutsEnabled());
    result.put("detailsSubmitted",
            account.getDetailsSubmitted());

    boolean testMode =
            stripeSecretKey.startsWith("sk_test_")
            || stripeSecretKey.startsWith("rk_test_");

    result.put("liveMode", !testMode);

    result.put("dashboardUrl",
            testMode
                ? "https://dashboard.stripe.com/test"
                : "https://dashboard.stripe.com");

    List<Map<String, Object>> destinations =
            new ArrayList<>();

    if (account.getExternalAccounts() != null
            && account.getExternalAccounts().getData() != null) {

        for (var destination :
                account.getExternalAccounts().getData()) {

            if (destination instanceof BankAccount bank) {

                Map<String, Object> item =
                        new LinkedHashMap<>();

                item.put("bankName", bank.getBankName());
                item.put("last4", bank.getLast4());
                item.put("currency", bank.getCurrency());
                item.put("status", bank.getStatus());
                item.put("defaultForCurrency",
                        bank.getDefaultForCurrency());

                destinations.add(item);
            }
        }
    }

    result.put("payoutDestinations", destinations);
    result.put("bankManagement", "Stripe Dashboard");

    if (account.getSettings() != null
            && account.getSettings().getPayouts() != null
            && account.getSettings().getPayouts()
                    .getSchedule() != null) {

        var schedule = account.getSettings()
                .getPayouts().getSchedule();

        result.put("payoutSchedule", schedule.getInterval());
        result.put("weeklyAnchor", schedule.getWeeklyAnchor());
        result.put("monthlyAnchor", schedule.getMonthlyAnchor());
    }

    return result;
}

/**
 * Retrieves public payment method availability.
 *
 * Online availability is verified through Stripe.
 *
 * @return accepted payment methods
 */
public Map<String, Object> getAcceptedPaymentMethods() {

    List<BusinessSettings> settings =
            businessSettingsRepository.findAll();

    if (settings.size() != 1) {

        throw new IllegalStateException(
                "Business settings are unavailable.");
    }

    BusinessSettings s = settings.get(0);

    boolean onlineAvailable = false;

    if (s.isOnlineCardEnabled()) {

        try {

        	Account account = verifiedStripeAccount();

        	boolean testMode =
        	        stripeSecretKey.startsWith("sk_test_")
        	        || stripeSecretKey.startsWith("rk_test_");

        	// Allow simulated payments in Stripe Test Mode.
        	// Live payments require an enabled Stripe account.
        	onlineAvailable = testMode
        	        || Boolean.TRUE.equals(account.getChargesEnabled());

        } catch (StripeException | IllegalStateException ex) {

            onlineAvailable = false;
        }
    }

    return Map.of(
            "onlineCardEnabled", s.isOnlineCardEnabled(),
            "onlineCardAvailable", onlineAvailable,
            "payAtPickupEnabled", s.isPayAtPickupEnabled(),
            "walletAvailability", "Managed by Stripe");
}

/**
 * Retrieves a verified original online payment.
 *
 * @param order existing order
 * @return verified payment intent
 * @throws StripeException if verification fails
 */
private PaymentIntent verifiedPaymentIntent(Order order)
        throws StripeException {

    if (order.getStripeSessionId() == null
            || order.getStripeSessionId().isBlank()) {

        throw new IllegalArgumentException(
                "No Stripe payment exists for this order.");
    }

    Session session = retrieveSession(
            order.getStripeSessionId());

    validateSessionForOrder(order, session);

    if (!isPaymentSuccessful(session)
            || session.getPaymentIntent() == null) {

        throw new IllegalStateException(
                "Original payment is not verified.");
    }

    PaymentIntent intent = PaymentIntent.retrieve(
            session.getPaymentIntent(),
            RequestOptions.builder()
                    .setApiKey(stripeSecretKey)
                    .build());

    if (!"succeeded".equalsIgnoreCase(intent.getStatus())
            || !"cad".equalsIgnoreCase(intent.getCurrency())
            || intent.getAmountReceived() == null
            || order.getTotalAmount() == null
            || BigDecimal.valueOf(
                    intent.getAmountReceived(), 2)
                    .compareTo(order.getTotalAmount()) != 0) {

        throw new IllegalStateException(
                "Payment amount could not be verified.");
    }

    return intent;
}

/**
 * Retrieves all provider refunds associated with
 * the verified original payment.
 *
 * @param intent verified payment intent
 * @return complete provider refund list
 * @throws StripeException if retrieval fails
 */
private List<Refund> getVerifiedRefunds(
        PaymentIntent intent)
        throws StripeException {

    RefundListParams params = RefundListParams.builder()
            .setPaymentIntent(intent.getId())
            .setLimit(100L)
            .build();

    List<Refund> history = new ArrayList<>();

    for (Refund refund : Refund.list(
            params,
            RequestOptions.builder()
                    .setApiKey(stripeSecretKey)
                    .build()).autoPagingIterable()) {

        history.add(refund);
    }

    return history;
}

/**
 * Determines the verified remaining refundable balance.
 *
 * Pending refunds also reserve refundable amounts.
 *
 * @param intent verified original payment
 * @param history existing refunds
 * @return remaining refundable balance
 */
private BigDecimal refundableBalance(
        PaymentIntent intent,
        List<Refund> history) {

    long reserved = history.stream()
            .filter(r ->
                !"failed".equalsIgnoreCase(r.getStatus())
                && !"canceled".equalsIgnoreCase(r.getStatus()))
            .mapToLong(Refund::getAmount)
            .sum();

    return BigDecimal.valueOf(
            Math.max(0L,
                intent.getAmountReceived() - reserved), 2);
}

/**
 * Retrieves verified payment details and refund history.
 *
 * @param order existing order
 * @return verified payment and refund information
 * @throws StripeException if provider retrieval fails
 */
public Map<String, Object> getVerifiedPaymentDetails(
        Order order) throws StripeException {

    Map<String, Object> result = new LinkedHashMap<>();

    result.put("orderId", order.getId());
    result.put("orderNumber", order.getOrderNumber());
    result.put("paymentMethod", order.getPaymentMethod());

    if ("Pay at Pickup".equalsIgnoreCase(
            order.getPaymentMethod())) {

        boolean paid = "Paid".equalsIgnoreCase(
                order.getPaymentStatus());

        result.put("actualAmountPaid",
                paid ? order.getTotalAmount()
                        : BigDecimal.ZERO);

        result.put("transactionReference", null);
        result.put("paymentDate", order.getPaymentRecordedAt());
        result.put("refundHistory", List.of());
        result.put("remainingRefundableBalance", null);
        result.put("directRefundAllowed", false);

        return result;
    }

    PaymentIntent intent = verifiedPaymentIntent(order);

    List<Refund> refunds = getVerifiedRefunds(intent);

    List<Map<String, Object>> history = new ArrayList<>();

    long successfulRefunds = 0L;

    for (Refund refund : refunds) {

        Map<String, Object> item = new LinkedHashMap<>();

        item.put("refundReference", refund.getId());
        item.put("amount",
                BigDecimal.valueOf(refund.getAmount(), 2));

        item.put("status", refund.getStatus());
        item.put("refundDate",
                Instant.ofEpochSecond(refund.getCreated()));

        item.put("method", "Original payment method");

        String reason = refund.getMetadata() == null
                ? null
                : refund.getMetadata().get("businessReason");

        item.put("reason",
                reason == null ? refund.getReason() : reason);

        history.add(item);

        if ("succeeded".equalsIgnoreCase(refund.getStatus())) {

            successfulRefunds += refund.getAmount();
        }
    }

    BigDecimal remaining = refundableBalance(intent, refunds);

    Instant paymentDate = null;

    if (intent.getLatestCharge() != null) {

        Charge charge = Charge.retrieve(
                intent.getLatestCharge(),
                RequestOptions.builder()
                        .setApiKey(stripeSecretKey)
                        .build());

        if (charge.getCreated() != null) {

            paymentDate = Instant.ofEpochSecond(
                    charge.getCreated());
        }
    }

    result.put("transactionReference", intent.getId());
    result.put("paymentDate", paymentDate);
    result.put("actualAmountPaid",
            BigDecimal.valueOf(intent.getAmountReceived(), 2));

    result.put("successfulRefundAmount",
            BigDecimal.valueOf(successfulRefunds, 2));

    result.put("remainingRefundableBalance", remaining);
    result.put("refundHistory", history);

    result.put("directRefundAllowed",
            "Completed".equalsIgnoreCase(order.getStatus())
            && remaining.signum() > 0);

    return result;
}

/**
 * Creates a full or partial Stripe refund for an
 * eligible completed order.
 *
 * Uses an idempotency key and existing refund history
 * to avoid repeating the same refund request.
 *
 * @param order completed order
 * @param amount requested refund amount
 * @param reason refund reason
 * @param requestId unique refund request identifier
 * @param requestedAt original request timestamp
 * @return verified provider refund
 * @throws StripeException if processing fails
 */
public Refund createAdditionalRefund(
        Order order,
        BigDecimal amount,
        String reason,
        String requestId,
        Instant requestedAt)
        throws StripeException {

    if (!"Completed".equalsIgnoreCase(order.getStatus())) {

        throw new IllegalArgumentException(
                "Only completed orders support direct refunds.");
    }

    if (amount == null || amount.signum() <= 0
            || amount.stripTrailingZeros().scale() > 2) {

        throw new IllegalArgumentException(
                "Enter a valid positive refund amount.");
    }

    if (reason == null || reason.isBlank()
            || reason.length() > 200) {

        throw new IllegalArgumentException(
                "A valid refund reason is required.");
    }

    if (requestId == null || requestedAt == null) {

        throw new IllegalArgumentException(
                "Refund request identification is required.");
    }

    String key = java.util.UUID.fromString(
            requestId).toString();

    PaymentIntent intent = verifiedPaymentIntent(order);

    List<Refund> history = getVerifiedRefunds(intent);

    for (Refund refund : history) {

        if (refund.getMetadata() != null
                && key.equals(
                    refund.getMetadata().get("requestId"))) {

            if (BigDecimal.valueOf(refund.getAmount(), 2)
                    .compareTo(amount) != 0
                    || !reason.trim().equals(
                        refund.getMetadata().get("businessReason"))) {

                throw new IllegalArgumentException(
                        "Refund request details have changed.");
            }

            return refund;
        }
    }

    Instant now = Instant.now();

    if (requestedAt.isAfter(now.plusSeconds(60))
            || requestedAt.isBefore(now.minusSeconds(900))) {

        throw new IllegalArgumentException(
                "Refund confirmation has expired. "
                + "Review the existing refund history.");
    }

    if (amount.compareTo(
            refundableBalance(intent, history)) > 0) {

        throw new IllegalArgumentException(
                "Refund exceeds the remaining refundable balance.");
    }

    RefundCreateParams params =
            RefundCreateParams.builder()
                .setPaymentIntent(intent.getId())
                .setAmount(
                    amount.movePointRight(2).longValueExact())
                .putMetadata("orderId",
                    String.valueOf(order.getId()))
                .putMetadata("requestId", key)
                .putMetadata("businessReason", reason.trim())
                .build();

    RequestOptions options = RequestOptions.builder()
            .setApiKey(stripeSecretKey)
            .setIdempotencyKey(
                "cookiegram-owner-refund-"
                + order.getId() + "-" + key)
            .build();

    return Refund.create(params, options);
}

}
