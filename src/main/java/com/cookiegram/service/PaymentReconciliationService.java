package com.cookiegram.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.cookiegram.model.Order;
import com.cookiegram.repository.OrderRepository;
import com.stripe.model.checkout.Session;

/**
 * Automatically reconciles pending Cookiegram payments.
 *
 * Confirms verified successful payments and releases
 * reserved inventory for verified expired payments.
 *
 */
@Service
public class PaymentReconciliationService {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(
                    PaymentReconciliationService.class);

    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final PaymentService paymentService;

    /**
     * Constructs the payment reconciliation service.
     *
     * @param orderRepository repository for customer orders
     * @param orderService service for order management
     * @param paymentService service for Stripe payments
     */
    public PaymentReconciliationService(
            OrderRepository orderRepository,
            OrderService orderService,
            PaymentService paymentService) {

        this.orderRepository = orderRepository;
        this.orderService = orderService;
        this.paymentService = paymentService;
    }

    /**
     * Reconciles pending online payments every five minutes.
     *
     * Successful payments are confirmed, expired unpaid
     * sessions are processed for stock restoration, and
     * open sessions retain their inventory reservations.
     */
    @Scheduled(
            initialDelay = 60000,
            fixedDelay = 300000)
    public void reconcilePendingPayments() {

        List<Order> orders = orderRepository
            .findByPaymentMethodAndPaymentStatusAndStripeSessionIdIsNotNull(
                    "Online Card",
                    "Payment Pending");

        for (Order order : orders) {

            try {

                String sessionId =
                        order.getStripeSessionId();

                if (sessionId.isBlank()) {
                    continue;
                }

                Session session =
                        paymentService.retrieveSession(
                                sessionId);

                if (paymentService
                        .isPaymentSuccessful(session)) {

                    orderService.markPaymentPaid(sessionId);

                    LOGGER.info(
                            "Payment reconciled for order {}",
                            order.getId());

                } else if (
                        "expired".equalsIgnoreCase(
                                session.getStatus())
                        && "unpaid".equalsIgnoreCase(
                                session.getPaymentStatus())) {

                    boolean released =
                            orderService.releaseExpiredPayment(
                                    order.getId());

                    if (released) {

                        LOGGER.info(
                                "Expired payment processed "
                                + "for order {}",
                                order.getId());
                    }
                }

            } catch (Exception exception) {

                LOGGER.warn(
                        "Payment reconciliation failed "
                        + "for order {}. Will retry later.",
                        order.getId());
            }
        }
    }
}
