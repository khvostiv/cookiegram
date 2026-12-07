package com.cookiegram.service;

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.cookiegram.model.Order;
import com.cookiegram.model.Staff;
import com.cookiegram.repository.OrderRepository;
import com.cookiegram.repository.StaffRepository;

@Service
public class BakerPreparationService {

    private final OrderRepository orders;
    private final StaffRepository staff;
    private final OrderService orderService;

    public BakerPreparationService(
            OrderRepository orders,
            StaffRepository staff,
            OrderService orderService) {

        this.orders = orders;
        this.staff = staff;
        this.orderService = orderService;
    }

    private Staff requireBaker(
            Principal principal,
            boolean lock) {

        if (principal == null) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN);
        }

        Staff member = staff
                .findByEmailIgnoreCase(principal.getName())
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.FORBIDDEN));

        if (lock) {
            member = staff.findByIdForUpdate(member.getId())
                    .orElseThrow(() ->
                            new ResponseStatusException(
                                    HttpStatus.FORBIDDEN));
        }

        if (!member.isActive()
                || !"BAKER".equalsIgnoreCase(member.getRole())
                || !member.hasPermission("MANAGE_PREPARATION")) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN);
        }

        return member;
    }

    @Transactional(readOnly = true)
    public List<Order> list(
            Principal principal,
            String status,
            String method,
            LocalDate date,
            String number) {

        Long staffId = requireBaker(
                principal, false).getId();

        if ("Pending".equalsIgnoreCase(status)) {

            return orders.findFilteredBakerOrders(
                    staffId, "", method, date, number)
                    .stream()
                    .filter(order ->
                            "Pending".equalsIgnoreCase(
                                    order.getStatus())
                            || "Order Placed".equalsIgnoreCase(
                                    order.getStatus()))
                    .toList();
        }

        return orders.findFilteredBakerOrders(
                staffId, status, method, date, number);
    }

    @Transactional(readOnly = true)
    public Order details(
            Principal principal,
            Long id) {

        Long staffId = requireBaker(
                principal, false).getId();

        return orders.findByIdAndBakerStaffId(id, staffId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Order unavailable."));
    }

    @Transactional
    public void update(
            Principal principal,
            Long id,
            String requested) {

        Long staffId = requireBaker(
                principal, true).getId();

        Order order = orders
                .findAssignedBakerOrderForUpdate(id, staffId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Order unavailable."));

        String status = order.getStatus();

        boolean paid =
                "Paid".equalsIgnoreCase(
                        order.getPaymentStatus());

        boolean pickup =
                "Pickup".equalsIgnoreCase(
                        order.getOrderMethod())
                && "Pay at Pickup".equalsIgnoreCase(
                        order.getPaymentMethod());

        if ("Payment Cancelled".equalsIgnoreCase(
                    order.getPaymentStatus())
                || "Refunded".equalsIgnoreCase(
                    order.getPaymentStatus())
                || (!paid && !pickup)) {

            throw new IllegalArgumentException(
                    "Order payment does not permit preparation.");
        }

        boolean start =
                ("Pending".equalsIgnoreCase(status)
                || "Order Placed".equalsIgnoreCase(status)
                || "Awaiting Payment".equalsIgnoreCase(status))
                && "Preparing".equalsIgnoreCase(requested);

        boolean finish =
                "Preparing".equalsIgnoreCase(status)
                && "Ready".equalsIgnoreCase(requested);

        if (!start && !finish) {

            throw new IllegalArgumentException(
                    "Invalid preparation status transition.");
        }

        orderService.updateOrderStatus(
                id, start ? "Preparing" : "Ready");
    }
}