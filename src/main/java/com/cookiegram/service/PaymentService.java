package com.cookiegram.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.cookiegram.model.Order;
import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.param.checkout.SessionCreateParams;

@Service
public class PaymentService {

    private static final BigDecimal COOKIE_PRICE =
            new BigDecimal("24.99");

    private static final BigDecimal DELIVERY_FEE =
            new BigDecimal("10.00");

    private static final BigDecimal HST_RATE =
            new BigDecimal("0.13");

    @Value("${stripe.secret-key:}")
    private String stripeSecretKey;

    @Value("${app.base-url:http://localhost:8080}")
    private String appBaseUrl;

    public void calculateTotals(Order order) {

        if (order.getQuantity() < 1 ||
                order.getQuantity() > 12) {

            throw new IllegalArgumentException(
                "Quantity must be between 1 and 12."
            );
        }

        BigDecimal subtotal =
            COOKIE_PRICE
                .multiply(BigDecimal.valueOf(order.getQuantity()))
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal deliveryFee = BigDecimal.ZERO
            .setScale(2, RoundingMode.HALF_UP);

        if ("GTA Delivery".equalsIgnoreCase(
                order.getOrderMethod())) {

            deliveryFee = DELIVERY_FEE;
        }

        BigDecimal taxableAmount =
            subtotal.add(deliveryFee);

        BigDecimal hst =
            taxableAmount
                .multiply(HST_RATE)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal total =
            taxableAmount
                .add(hst)
                .setScale(2, RoundingMode.HALF_UP);

        order.setUnitPrice(COOKIE_PRICE);
        order.setSubtotal(subtotal);
        order.setDeliveryFee(deliveryFee);
        order.setHstAmount(hst);
        order.setTotalAmount(total);
    }

    public Session createCheckoutSession(Order order)
            throws StripeException {

        if (stripeSecretKey == null ||
                stripeSecretKey.isBlank()) {

            throw new IllegalStateException(
                "Stripe Test Mode key is not configured."
            );
        }

        if (order.getId() == null ||
                order.getOrderNumber() == null) {

            throw new IllegalArgumentException(
                "Order must be saved before starting payment."
            );
        }

        calculateTotals(order);

        Stripe.apiKey = stripeSecretKey;

        long totalInCents =
            order.getTotalAmount()
                .movePointRight(2)
                .longValueExact();

        SessionCreateParams.LineItem.PriceData.ProductData
            productData =
                SessionCreateParams.LineItem.PriceData.ProductData
                    .builder()
                    .setName("CookieGram Order " +
                        order.getOrderNumber())
                    .build();

        SessionCreateParams.LineItem.PriceData priceData =
            SessionCreateParams.LineItem.PriceData
                .builder()
                .setCurrency("cad")
                .setUnitAmount(totalInCents)
                .setProductData(productData)
                .build();

        SessionCreateParams.LineItem lineItem =
            SessionCreateParams.LineItem
                .builder()
                .setQuantity(1L)
                .setPriceData(priceData)
                .build();

        SessionCreateParams params =
            SessionCreateParams
                .builder()
                .setMode(
                    SessionCreateParams.Mode.PAYMENT
                )
                .addAllowedPaymentMethodType(
                	    SessionCreateParams.AllowedPaymentMethodType.CARD
                	)
                
                .setCustomerEmail(order.getEmail())
                .setSuccessUrl(
                    appBaseUrl +
                    "/payment/success" +
                    "?session_id={CHECKOUT_SESSION_ID}"
                )
                .setCancelUrl(
                    appBaseUrl +
                    "/payment/cancel" +
                    "?orderNumber=" +
                    order.getOrderNumber()
                )
                .putMetadata(
                    "orderId",
                    String.valueOf(order.getId())
                )
                .putMetadata(
                    "orderNumber",
                    order.getOrderNumber()
                )
                .addLineItem(lineItem)
                .build();

        return Session.create(params);
    }

    public Session retrieveSession(String sessionId)
            throws StripeException {

        if (stripeSecretKey == null ||
                stripeSecretKey.isBlank()) {

            throw new IllegalStateException(
                "Stripe Test Mode key is not configured."
            );
        }

        Stripe.apiKey = stripeSecretKey;

        return Session.retrieve(sessionId);
    }

    public boolean isPaymentSuccessful(Session session) {

        return session != null &&
            "paid".equalsIgnoreCase(
                session.getPaymentStatus()
            );
    }
}