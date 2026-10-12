package com.cookiegram.controller;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {

    // =====================================================
    // PUBLIC PAGES
    // =====================================================

    @GetMapping("/")
    public String home() {
        return "index";
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/register")
    public String register() {
        return "register";
    }

    @GetMapping("/forgot-password")
    public String forgotPassword() {
        return "forgot-password";
    }


    // =====================================================
    // CUSTOMER
    // =====================================================

    @GetMapping("/customer")
    public String customer(Model model) {

        List<Map<String, String>> promotions = List.of(

            Map.of(
                "badge", "COOKIEGRAM SPECIAL",
                "title", "$5 OFF YOUR COOKIEGRAM",
                "description",
                "A sample limited-time promotion displayed from the CookieGram server.",
                "code", "DEMO5"
            ),

            Map.of(
                "badge", "CELEBRATION SPECIAL",
                "title", "MAKE THEIR DAY SWEETER",
                "description",
                "Personalize a pizza-sized chocolate chip CookieGram with your own icing message.",
                "code", "CELEBRATE"
            )
        );

        model.addAttribute("promotions", promotions);

        return "customer";
    }


    // =====================================================
    // CUSTOMER / GUEST ORDER FLOW
    // =====================================================

    @GetMapping("/cookie-details")
    public String cookieDetails() {
        return "cookie-details";
    }

    @GetMapping("/cart")
    public String cart() {
        return "cart";
    }

    @GetMapping("/pickup-delivery")
    public String pickupDelivery() {
        return "pickup-delivery";
    }

    @GetMapping("/customer-information")
    public String customerInformation() {
        return "customer-information";
    }

    @GetMapping("/order-review")
    public String orderReview() {
        return "order-review";
    }

    @GetMapping("/order-confirmation")
    public String orderConfirmation() {
        return "order-confirmation";
    }


    // =====================================================
    // OWNER / ADMIN
    // =====================================================

    @GetMapping("/owner-login")
    public String ownerLogin() {
        return "owner-login";
    }
        
    // =====================================================
    // BAKER
    // =====================================================

    @GetMapping("/baker-login")
    public String bakerLogin() {
        return "baker-login";
    }
    
    }