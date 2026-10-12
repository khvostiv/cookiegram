package com.cookiegram.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.cookiegram.model.Order;
import com.cookiegram.service.OrderService;

@Controller
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }


    // OWNER DASHBOARD
    @GetMapping("/owner")
    public String ownerDashboard(Model model) {

        model.addAttribute("orders", orderService.getAllOrders());

        return "owner";
    }


    // OWNER ORDER DETAILS
    @GetMapping("/owner/order")
    public String ownerOrder(
            @RequestParam("id") Long id,
            Model model) {

        return orderService.getOrderById(id)
            .map(order -> {

                model.addAttribute("order", order);

                return "owner-order";
            })
            .orElse("redirect:/owner");
    }


    // OWNER UPDATE STATUS PAGE
    @GetMapping("/owner/order/status")
    public String ownerOrderStatus(
            @RequestParam("id") Long id,
            Model model) {

        return orderService.getOrderById(id)
            .map(order -> {

                model.addAttribute("order", order);

                return "owner-order-status";
            })
            .orElse("redirect:/owner");
    }


    // OWNER SAVE STATUS
    @PostMapping("/owner/order/status")
    public String updateOwnerOrderStatus(
            @RequestParam("id") Long id,
            @RequestParam("orderStatus") String orderStatus) {

        Order updatedOrder =
            orderService.updateOrderStatus(id, orderStatus);

        if (updatedOrder == null) {
            return "redirect:/owner";
        }

        return "redirect:/owner/order?id=" + id;
    }


    // BAKER DASHBOARD
    @GetMapping("/baker")
    public String bakerDashboard(Model model) {

        List<Order> orders = orderService.getAllOrders();

        model.addAttribute("orders", orders);
        model.addAttribute("today", LocalDate.now());

        return "baker";
    }


    // BAKER ORDER DETAILS
    @GetMapping("/baker/order")
    public String bakerOrder(
            @RequestParam("id") Long id,
            Model model) {

        return orderService.getOrderById(id)
            .map(order -> {

                model.addAttribute("order", order);

                return "baker-order";
            })
            .orElse("redirect:/baker");
    }
    
 // BAKER UPDATE STATUS PAGE
    @GetMapping("/baker/order/status")
    public String bakerOrderStatus(
            @RequestParam("id") Long id,
            Model model) {

        return orderService.getOrderById(id)
            .map(order -> {

                model.addAttribute("order", order);

                return "baker-order-status";
            })
            .orElse("redirect:/baker");
    }


    // BAKER SAVE STATUS
    @PostMapping("/baker/order/status")
    public String updateBakerOrderStatus(
            @RequestParam("id") Long id,
            @RequestParam("orderStatus") String orderStatus) {

        Order updatedOrder =
            orderService.updateOrderStatus(id, orderStatus);

        if (updatedOrder == null) {
            return "redirect:/baker";
        }

        return "redirect:/baker/order?id=" + id;
    }
}