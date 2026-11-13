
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

    @GetMapping("/payment")
    public String paymentPage() {
        return "payment";
    }

    @GetMapping("/gift-recipient")
    public String giftRecipientPage() {
        return "gift-recipient";
    }

    @GetMapping("/order-confirmation")
    public String orderConfirmationPage(
            @RequestParam("orderNumber") String orderNumber,
            Model model) {

        return orderService.getOrderByOrderNumber(orderNumber)
            .map(order -> {
                model.addAttribute("order", order);
                return "order-confirmation";
            })
            .orElse("redirect:/");
    }

    @GetMapping("/owner")
    public String ownerDashboard(Model model) {

        model.addAttribute("orders", orderService.getAllOrders());

        return "owner";
    }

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

    @GetMapping("/baker")
    public String bakerDashboard(Model model) {

        List<Order> orders = orderService.getAllOrders();

        model.addAttribute("orders", orders);
        model.addAttribute("today", LocalDate.now());

        return "baker";
    }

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

    @PostMapping("/guest/order")
    public String submitGuestOrder(
            @RequestParam("icingColor") String icingColor,
            @RequestParam("cookieMessage") String cookieMessage,
            @RequestParam("quantity") int quantity,
            @RequestParam("orderMethod") String orderMethod,
            @RequestParam("requiredDate") String requiredDate,
            @RequestParam("firstName") String firstName,
            @RequestParam("lastName") String lastName,
            @RequestParam("email") String email,
            @RequestParam("phone") String phone) {

        Order order = new Order();

        order.setIcingColor(icingColor);
        order.setCookieMessage(cookieMessage);
        order.setQuantity(quantity);

        order.setOrderMethod(orderMethod);
        order.setRequiredDate(LocalDate.parse(requiredDate));

        order.setFirstName(firstName);
        order.setLastName(lastName);
        order.setEmail(email);
        order.setPhone(phone);

        Order savedOrder =
            orderService.createGuestOrder(order);

        return "redirect:/order-confirmation?orderNumber="
            + savedOrder.getOrderNumber();
    }
}
