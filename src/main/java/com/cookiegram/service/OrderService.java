
package com.cookiegram.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.cookiegram.model.Order;
import com.cookiegram.repository.OrderRepository;

@Service
public class OrderService {

    private final OrderRepository orderRepository;

    public OrderService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    public Order saveOrder(Order order) {
        return orderRepository.save(order);
    }

    public List<Order> getAllOrders() {
        return orderRepository.findAll();
    }

    public Optional<Order> getOrderById(Long id) {
        return orderRepository.findById(id);
    }

    public Optional<Order> getOrderByOrderNumber(String orderNumber) {
        return orderRepository.findByOrderNumber(orderNumber);
    }
    
    public List<Order> getOrdersForCustomer(String email) {
        return orderRepository
            .findByCustomer_EmailIgnoreCaseOrderByRequiredDateDesc(email);
    }

    public Optional<Order> getCustomerOrderById(
            Long id,
            String email) {

        return orderRepository
            .findByIdAndCustomer_EmailIgnoreCase(id, email);
    }
    
    public Optional<Order> prepareReorder(
            Long id,
            String email) {

        Optional<Order> originalOrder =
            orderRepository
                .findByIdAndCustomer_EmailIgnoreCase(
                    id,
                    email
                );

        if (originalOrder.isEmpty()) {
            return Optional.empty();
        }

        Order original = originalOrder.get();

        Order reorder = new Order();

        reorder.setProductName(
            original.getProductName()
        );

        reorder.setIcingColor(
            original.getIcingColor()
        );

        reorder.setCookieMessage(
            original.getCookieMessage()
        );

        reorder.setQuantity(
            original.getQuantity()
        );

        reorder.setCustomer(
            original.getCustomer()
        );

        return Optional.of(reorder);
    }

    public Order updateOrderStatus(Long id, String newStatus) {

        Optional<Order> existingOrder = orderRepository.findById(id);

        if (existingOrder.isPresent()) {

            Order order = existingOrder.get();

            order.setStatus(newStatus);

            return orderRepository.save(order);
        }

        return null;
    }

    public Order createGuestOrder(Order order) {

        order.setProductName("Chocolate Chip Cookie Pizza");
        order.setStatus("Order Placed");
        order.setRequiredTime("Not specified");

        order.setUnitPrice(new java.math.BigDecimal("24.99"));

        if (order.getOrderMethod() != null
                && order.getOrderMethod().toLowerCase().contains("delivery")) {

            order.setDeliveryFee(new java.math.BigDecimal("10.00"));

        } else {

            order.setDeliveryFee(java.math.BigDecimal.ZERO);
        }

        Order savedOrder = orderRepository.save(order);

        savedOrder.setOrderNumber(
            String.format("CG-%04d", 999 + savedOrder.getId())
        );

        return orderRepository.save(savedOrder);
    }
}
