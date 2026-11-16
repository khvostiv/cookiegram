package com.cookiegram.repository;

import java.util.Optional;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.cookiegram.model.Order;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findByOrderNumber(String orderNumber);
    List<Order> findByCustomer_EmailIgnoreCaseOrderByRequiredDateDesc(
            String email);

    Optional<Order> findByIdAndCustomer_EmailIgnoreCase(
            Long id,
            String email);

    Optional<Order> findByCheckoutToken(String checkoutToken);

    Optional<Order> findByStripeSessionId(String stripeSessionId);
}