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

	// Save a new order or save changes to an existing order
	public Order saveOrder(Order order) {
		return orderRepository.save(order);
	}

	// Get all customer orders
	public List<Order> getAllOrders() {
		return orderRepository.findAll();
	}

	// Find an order using its database ID
	public Optional<Order> getOrderById(Long id) {
		return orderRepository.findById(id);
	}

	// Find an order using the order number
	public Optional<Order> getOrderByOrderNumber(String orderNumber) {
		return orderRepository.findByOrderNumber(orderNumber);
	}

	// Update the status of an order
	public Order updateOrderStatus(Long id, String newStatus) {

		Optional<Order> existingOrder = orderRepository.findById(id);

		if (existingOrder.isPresent()) {

			Order order = existingOrder.get();

			order.setStatus(newStatus);

			return orderRepository.save(order);
		}

		return null;
	}

	// Create and save a guest order
	public Order createGuestOrder(Order order) {

		// Set default product details
		order.setProductName("Chocolate Chip Cookie Pizza");
		order.setStatus("Pending");
		order.setRequiredTime("Not specified");

		// Set cookie price
		order.setUnitPrice(new java.math.BigDecimal("24.99"));

		// Add delivery fee if delivery is selected
		if (order.getOrderMethod() != null && order.getOrderMethod().toLowerCase().contains("delivery")) {
			order.setDeliveryFee(new java.math.BigDecimal("10.00"));
		} else {
			order.setDeliveryFee(java.math.BigDecimal.ZERO);
		}

		// Save order first to get its ID
		Order savedOrder = orderRepository.save(order);

		// Create order number
		savedOrder.setOrderNumber(String.format("CG-%04d", 999 + savedOrder.getId()));

		// Save order number
		return orderRepository.save(savedOrder);
	}

}