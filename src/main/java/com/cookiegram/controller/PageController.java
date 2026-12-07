package com.cookiegram.controller;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {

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

    @GetMapping("/owner-login")
    public String ownerLogin() {
        return "owner-login";
    }

    @GetMapping("/baker-login")
    public String bakerLogin() {
        return "baker-login";
    }
    
    /**
     * Opens the Promotions and Flash Sales management page.
     *
     * @return owner promotions template
     */
    @GetMapping("/owner/promotions")
    public String ownerPromotions() {
        return "owner-promotions";
    }

    /**
     * Opens the Business Hours and Closures management page.
     *
     * @return business hours template
     */
    @GetMapping("/owner/business-hours")
    public String ownerBusinessHours() {
        return "owner-business-hours";
    }

    /**
     * Opens the Contact and Business Information page.
     *
     * @return business information template
     */
    @GetMapping("/owner/business-information")
    public String ownerBusinessInformation() {
        return "owner-business-information";
    }

    /**
     * Opens the About CookieGram management page.
     *
     * @return About CookieGram template
     */
    @GetMapping("/owner/about")
    public String ownerAbout() {
        return "owner-about";
    }

    /**
     * Opens the Logo and Branding management page.
     *
     * @return branding management template
     */
    @GetMapping("/owner/branding")
    public String ownerBranding() {
        return "owner-branding";
    }

    /**
     * Opens the public product catalogue.
     *
     * @return product catalogue template
     */
    @GetMapping("/products")
    public String products() {
        return "products";
    }

    /**
     * Opens the public frequently asked questions page.
     *
     * @return FAQ template
     */
    @GetMapping("/faq")
    public String faq() {
        return "faq";
    }

    /**
     * Opens the public customer reviews page.
     *
     * @return customer reviews template
     */
    @GetMapping("/reviews")
    public String reviews() {
        return "reviews";
    }
}
