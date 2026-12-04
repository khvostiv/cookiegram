package com.cookiegram.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.cookiegram.service.CustomerService;
import java.security.Principal;

import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.cookiegram.model.Customer;
import com.cookiegram.model.Order;
import com.cookiegram.service.OrderService;

@Controller
public class CustomerController {

    private final CustomerService customerService;
    private final OrderService orderService;

    public CustomerController(
            CustomerService customerService,
            OrderService orderService) {

        this.customerService = customerService;
        this.orderService = orderService;
    }

    @PostMapping("/register")
    public String registerCustomer(
            @RequestParam String firstName,
            @RequestParam String lastName,
            @RequestParam String email,
            @RequestParam String password,
            @RequestParam String confirmPassword,
            RedirectAttributes redirectAttributes) {

        if (!password.equals(confirmPassword)) {
            redirectAttributes.addFlashAttribute(
                "registrationError",
                "Passwords must match."
            );

            return "redirect:/register";
        }

        try {

            customerService.registerCustomer(
                firstName,
                lastName,
                email,
                password
            );

            redirectAttributes.addFlashAttribute(
                "registrationSuccess",
                "Account created successfully. Please log in."
            );

            return "redirect:/login";

        } catch (IllegalArgumentException e) {

            redirectAttributes.addFlashAttribute(
                "registrationError",
                e.getMessage()
            );

            return "redirect:/register";
        }
    }
    
    @GetMapping("/customer/account")
    public String customerAccount(
            Principal principal,
            Model model) {

        Customer customer = customerService
            .findByEmail(principal.getName())
            .orElseThrow();

        model.addAttribute("customer", customer);

        return "customer-account";
    }

    @GetMapping("/customer/orders")
    public String customerOrders(
            Principal principal,
            Model model) {

        model.addAttribute(
            "orders",
            orderService.getOrdersForCustomer(
                principal.getName()
            )
        );

        return "customer-order-history";
    }

    @GetMapping("/customer/order")
    public String customerOrder(
            @RequestParam Long id,
            Principal principal,
            Model model) {

        Order order = orderService
            .getCustomerOrderById(
                id,
                principal.getName()
            )
            .orElseThrow();

        model.addAttribute("order", order);

        return "customer-order-details";
    }
    
    @GetMapping("/customer/order/reorder")
    public String reorder(
            @RequestParam Long id,
            Principal principal,
            Model model,
            RedirectAttributes redirectAttributes) {

        Order reorder = orderService
            .prepareReorder(id, principal.getName())
            .orElse(null);

        if (reorder == null) {

            redirectAttributes.addFlashAttribute(
                "orderError",
                "Order could not be found."
            );

            return "redirect:/customer/orders";
        }

        model.addAttribute("reorder", reorder);

        return "cookie-details";
    }
}