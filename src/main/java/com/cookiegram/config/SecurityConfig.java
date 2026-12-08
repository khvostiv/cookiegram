package com.cookiegram.config;

import java.io.IOException;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.cookiegram.model.Customer;
import com.cookiegram.repository.CustomerRepository;
import com.cookiegram.model.Staff;
import com.cookiegram.repository.StaffRepository;

@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    UserDetailsService userDetailsService(
            CustomerRepository customerRepository,
            StaffRepository staffRepository) {

        return username -> {

            Staff staff = staffRepository
                    .findByEmailIgnoreCase(username)
                    .orElse(null);

            if (staff != null) {

                return User.withUsername(staff.getEmail())
                        .password(staff.getPassword())
                        .roles(staff.getRole().toUpperCase())
                        .disabled(!staff.isActive())
                        .build();
            }

            Customer customer = customerRepository
                    .findByEmailIgnoreCase(username)
                    .orElse(null);

            if (customer != null) {

                return new CustomerSessionUser(customer);
            }

            throw new UsernameNotFoundException("User not found");
        };
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            StaffRepository staffRepository,
            CustomerRepository customerRepository) throws Exception {

        http.addFilterBefore(
                new StaffAccessFilter(staffRepository),
                org.springframework.security.web.access.intercept.AuthorizationFilter.class)
            .addFilterBefore(new CustomerAccessFilter(customerRepository),
                org.springframework.security.web.access.intercept.AuthorizationFilter.class)

            .authorizeHttpRequests(auth -> auth

                .requestMatchers(
                	"/", "/about-us", "/login", "/owner-login", "/baker-login",
                    "/order-taking-login", "/delivery-login",
                    "/register", "/forgot-password", "/reset-password",
                    "/cookie-details", "/cart", "/pickup-delivery",
                    "/customer-information", "/order-review",
                    "/payment/**", "/error",
                    "/order-confirmation",
                    "/guest/order", "/gift-recipient",
                    "/css/**", "/js/**", "/images/**",
                    "/cookie-details.js",
                    "/product-photo.js",
                    "/business-sync.js",
                    "/api/business/status",
                    "/api/business/hours",
                    "/api/business/fulfilment-availability",
                    "/api/business/information",
                    "/api/promotions",
                    "/api/promotions/price/**")
                .permitAll()

                .requestMatchers(
                    org.springframework.http.HttpMethod.GET,
                    "/products", "/faq", "/reviews", "/write-review",
                    "/api/faqs", "/api/reviews",
                    "/customer/api/products",
                    "/guest/api/csrf",
                    "/guest/api/orders/details",
                    "/bulk-orders")
                .permitAll()

                .requestMatchers(
                    org.springframework.http.HttpMethod.POST,
                    "/guest/api/orders/cancel",
                    "/guest/api/orders/change",
                    "/api/reviews",
                    "/api/bulk-orders/guest",
                    "/api/bulk-orders/guest/track",
                    "/api/bulk-orders/guest/payment")
                .permitAll()

                .requestMatchers(
                    org.springframework.http.HttpMethod.GET,
                    "/change-order",
                    "/cancellation-reason",
                    "/refund-details",
                    "/cancellation-confirmation")
                .permitAll()

                .requestMatchers(
                    org.springframework.http.HttpMethod.POST,
                    "/review-order-changes",
                    "/confirm-order-changes",
                    "/refund-details",
                    "/review-cancellation",
                    "/confirm-cancellation")
                .permitAll()

                .requestMatchers(
                    org.springframework.http.HttpMethod.GET,
                    "/owner/api/csrf")
                .hasAnyRole(
                    "OWNER", "ADMIN", "BAKER",
                    "ORDER_TAKING", "DELIVERY")

                .requestMatchers(
                    "/owner/business-information",
                    "/owner/business-hours",
                    "/owner/about",
                    "/owner/branding",
                    "/owner/api/business",
                    "/owner/api/business/contact",
                    "/owner/api/business/about",
                    "/owner/api/business/branding",
                    "/owner/api/business/about/photo",
                    "/owner/api/business/branding/defaults",
                    "/owner/api/business/logo",
                    "/owner/api/business/hours",
                    "/owner/api/business/hours/*",
                    "/owner/api/business/closures",
                    "/owner/api/business/closures/*",
                    "/owner/api/business/ordering-status",
                    "/owner/api/business/status",
                    "/owner/api/business/fulfilment-availability",
                    "/owner/api/business/fulfilment-settings")
                .access(permissionAccess(
                    staffRepository,
                    "MANAGE_BUSINESS_SETTINGS",
                    "OWNER", "ADMIN", "BAKER",
                    "ORDER_TAKING", "DELIVERY"))

                .requestMatchers(
                    "/h2-console/**",
                    "/owner", "/owner/**")
                .hasRole("OWNER")

                .requestMatchers(
                    "/staff/api/inquiries",
                    "/staff/api/inquiries/**")
                .access(permissionAccess(
                    staffRepository,
                    "RESPOND_INQUIRIES",
                    "BAKER", "ORDER_TAKING",
                    "DELIVERY", "ADMIN"))

                .requestMatchers("/baker/inquiries")
                .access(permissionAccess(
                    staffRepository,
                    "RESPOND_INQUIRIES", "BAKER"))

                .requestMatchers("/baker", "/baker/**")
                .access(permissionAccess(
                    staffRepository,
                    "MANAGE_PREPARATION", "BAKER"))

                .requestMatchers("/staff/api/payment-status")
                .access(permissionAccess(
                    staffRepository,
                    "MANAGE_ORDERS", "ORDER_TAKING"))

                .requestMatchers("/order-taking/inquiries")
                .access(permissionAccess(
                    staffRepository,
                    "RESPOND_INQUIRIES", "ORDER_TAKING"))

                .requestMatchers(
                    org.springframework.http.HttpMethod.GET,
                    "/order-taking")
                .hasRole("ORDER_TAKING")

                .requestMatchers("/order-taking/**")
                .access(permissionAccess(
                    staffRepository,
                    "MANAGE_ORDERS", "ORDER_TAKING"))

                .requestMatchers("/delivery/inquiries")
                .access(permissionAccess(
                    staffRepository,
                    "RESPOND_INQUIRIES", "DELIVERY"))

                .requestMatchers(
                    org.springframework.http.HttpMethod.GET,
                    "/delivery")
                .hasRole("DELIVERY")

                .requestMatchers("/delivery/**")
                .access(permissionAccess(
                    staffRepository,
                    "MANAGE_DELIVERY", "DELIVERY"))

                .requestMatchers(
                    "/customer",
                    "/customer/**",
                    "/my-reviews",
                    "/ask-question",
                    "/track-inquiry")
                .hasRole("CUSTOMER")

                .anyRequest().authenticated())

            .csrf(csrf ->
                csrf.ignoringRequestMatchers("/h2-console/**"))

            .headers(headers ->
                headers.frameOptions(frame -> frame.sameOrigin()))

            .formLogin(form -> form

                .loginPage("/login")

                .successHandler(
                    roleBasedSuccessHandler(staffRepository))

                .failureHandler((request, response, exception) -> {

                    String referer = request.getHeader("Referer");

                    if (referer != null &&
                            referer.contains("/order-taking-login")) {

                        response.sendRedirect("/order-taking-login?error");
                        return;
                    }

                    if (referer != null &&
                            referer.contains("/delivery-login")) {

                        response.sendRedirect("/delivery-login?error");
                        return;
                    }

                    if (referer != null &&
                            referer.contains("/baker-login")) {

                        response.sendRedirect("/baker-login?error");
                        return;
                    }

                    if (referer != null &&
                            referer.contains("/owner-login")) {

                        response.sendRedirect("/owner-login?error");
                        return;
                    }

                    response.sendRedirect("/login?error");
                })

                .permitAll())

            .logout(logout -> logout

                .logoutUrl("/logout")

                .logoutSuccessHandler(
                    (request, response, authentication) -> {

                    if (authentication != null &&
                            authentication.getAuthorities().stream()
                            .anyMatch(authority ->
                                authority.getAuthority()
                                    .equals("ROLE_BAKER"))) {

                        response.sendRedirect("/baker-login?logout");
                        return;
                    }

                    if (authentication != null &&
                            authentication.getAuthorities().stream()
                            .anyMatch(authority ->
                                authority.getAuthority()
                                    .equals("ROLE_OWNER"))) {

                        response.sendRedirect("/owner-login?logout");
                        return;
                    }

                    if (authentication != null &&
                            authentication.getAuthorities().stream()
                            .anyMatch(authority ->
                                authority.getAuthority()
                                    .equals("ROLE_ORDER_TAKING"))) {

                        response.sendRedirect("/order-taking-login?logout");
                        return;
                    }

                    if (authentication != null &&
                            authentication.getAuthorities().stream()
                            .anyMatch(authority ->
                                authority.getAuthority()
                                    .equals("ROLE_DELIVERY"))) {

                        response.sendRedirect("/delivery-login?logout");
                        return;
                    }

                    response.sendRedirect("/login?logout");
                })

                .permitAll());

        return http.build();
    }

    @Bean
    AuthenticationSuccessHandler roleBasedSuccessHandler(
            StaffRepository staffRepository) {

        return new AuthenticationSuccessHandler() {

            @Override
            public void onAuthenticationSuccess(
                    HttpServletRequest request,
                    HttpServletResponse response,
                    Authentication authentication)
                    throws IOException, ServletException {

                var roles = AuthorityUtils.authorityListToSet(
                        authentication.getAuthorities());

                if (!roles.contains("ROLE_CUSTOMER")) {

                    staffRepository.findByEmailIgnoreCase(
                                authentication.getName())
                            .filter(Staff::isActive)
                            .ifPresent(member ->
                                request.getSession(true).setAttribute(
                                    StaffAccessFilter.SESSION_STAMP,
                                    StaffAccessFilter.securityStamp(member)));
                }

                if (roles.contains("ROLE_OWNER")) {

                    response.sendRedirect("/owner");
                    return;
                }

                if (roles.contains("ROLE_BAKER")) {

                    response.sendRedirect("/baker");
                    return;
                }

                if (roles.contains("ROLE_ORDER_TAKING")) {

                    response.sendRedirect("/order-taking");
                    return;
                }

                if (roles.contains("ROLE_DELIVERY")) {

                    response.sendRedirect("/delivery");
                    return;
                }

                if (roles.contains("ROLE_CUSTOMER")) {
                    if (!(authentication.getPrincipal() instanceof CustomerSessionUser customer)) {
                        org.springframework.security.core.context.SecurityContextHolder.clearContext();
                        var session = request.getSession(false);
                        if (session != null) session.invalidate();
                        response.sendRedirect("/login?error");
                        return;
                    }
                    request.getSession(true).setAttribute(CustomerAccessFilter.SESSION_STAMP,
                            customer.getSecurityStamp());
                    response.sendRedirect("/customer");
                    return;
                }

                response.sendRedirect("/");
            }
        };
    }

    private org.springframework.security.authorization.AuthorizationManager<
            org.springframework.security.web.access.intercept.RequestAuthorizationContext>
            permissionAccess(
                StaffRepository repository,
                String permission,
                String... roles) {

        java.util.Set<String> permittedRoles =
                java.util.Set.of(roles);

        return (authentication, context) -> {

            Authentication auth = authentication.get();

            if (auth == null || !auth.isAuthenticated()) {

                return new org.springframework.security.authorization
                        .AuthorizationDecision(false);
            }

            boolean allowed = repository
                    .findByEmailIgnoreCase(auth.getName())
                    .filter(Staff::isActive)
                    .filter(member ->
                        member.getRole() != null &&
                        permittedRoles.contains(
                            member.getRole().toUpperCase(
                                java.util.Locale.ROOT)))
                    .filter(member ->
                        auth.getAuthorities().stream()
                            .anyMatch(authority ->
                                authority.getAuthority().equals(
                                    "ROLE_" +
                                    member.getRole().toUpperCase(
                                        java.util.Locale.ROOT))))
                    .filter(member ->
                        member.hasPermission(permission))
                    .isPresent();

            return new org.springframework.security.authorization
                    .AuthorizationDecision(allowed);
        };
    }
}