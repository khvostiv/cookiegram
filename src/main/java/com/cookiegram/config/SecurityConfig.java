package com.cookiegram.config;

import java.io.IOException;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;

import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import com.cookiegram.model.Customer;
import com.cookiegram.repository.CustomerRepository;

import com.cookiegram.model.Staff;
import com.cookiegram.repository.StaffRepository;

/**
 * Configures authentication, authorization, login, logout, password encoding,
 * and role-based access for CookieGram.
 *
 * Customer and staff accounts are loaded from the database, while protected
 * pages are restricted according to user roles.
 */
@Configuration
public class SecurityConfig {

	/**
	 * Provides the password encoder used to securely store and verify account
	 * passwords.
	 *
	 * @return configured password encoder
	 */
	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}

	/**
	 * Loads customer and staff accounts from the database for Spring Security
	 * authentication.
	 *
	 * @param customerRepository repository for customer accounts
	 * @param staffRepository    repository for staff accounts
	 * @return database-backed user details service
	 */
	@Bean
	UserDetailsService userDetailsService(CustomerRepository customerRepository, StaffRepository staffRepository) {

		return username -> {

			// Check staff accounts first
			Staff staff = staffRepository.findByEmailIgnoreCase(username).orElse(null);

			if (staff != null) {

				return User.withUsername(staff.getEmail()).password(staff.getPassword())
						.roles(staff.getRole().toUpperCase()).disabled(!staff.isActive()).build();
			}

			// Check customer accounts
			Customer customer = customerRepository.findByEmailIgnoreCase(username).orElse(null);

			if (customer != null) {

				return User.withUsername(customer.getEmail()).password(customer.getPassword()).roles("CUSTOMER")
						.build();
			}

			throw new UsernameNotFoundException("User not found");
		};
	}

	/**
	 * Configures application security rules.
	 *
	 * Defines public pages, role-based access for Owner, Baker, and Customer pages,
	 * login handling, logout handling, and H2 console access.
	 *
	 * @param http Spring Security HTTP configuration
	 * @return configured security filter chain
	 * @throws Exception if the security configuration cannot be created
	 */
	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, StaffRepository staffRepository) throws Exception {

		http.addFilterBefore(new StaffAccessFilter(staffRepository),
				org.springframework.security.web.access.intercept.AuthorizationFilter.class)
		.authorizeHttpRequests(auth -> auth

			    // Public pages and guest ordering
			    .requestMatchers(
			        "/", "/login", "/owner-login", "/baker-login",
			        "/order-taking-login", "/delivery-login",
			        "/register", "/forgot-password",
			        "/cookie-details", "/cart", "/pickup-delivery",
			        "/customer-information", "/order-review",
			        "/payment/**", "/error",
			        "/order-confirmation",
			        "/guest/order", "/gift-recipient",
			        "/css/**", "/js/**", "/images/**",
			        "/cookie-details.js",
			        "/api/business/status",
			        "/api/business/hours",
			        "/api/business/fulfilment-availability",
			        "/api/business/information",
			        "/api/promotions",
			        "/api/promotions/price/**")
			    .permitAll()

			    // Public read-only APIs and catalogue pages
			    .requestMatchers(
			        org.springframework.http.HttpMethod.GET,
			        "/products", "/faq", "/reviews",
			        "/api/faqs", "/api/reviews",
			        "/customer/api/products",
			        "/guest/api/csrf",
			        "/guest/api/orders/details")
			    .permitAll()

			    // Guest order management
			    .requestMatchers(
			        org.springframework.http.HttpMethod.POST,
			        "/guest/api/orders/cancel",
			        "/guest/api/orders/change")
			    .permitAll()

			    // Order changes and cancellation pages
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

			    // CSRF tokens for authenticated staff
			    .requestMatchers(
			        org.springframework.http.HttpMethod.GET,
			        "/owner/api/csrf")
			    .hasAnyRole(
			        "OWNER", "ADMIN", "BAKER",
			        "ORDER_TAKING", "DELIVERY")

			    // Authorized non-financial business settings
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
			        "/owner/api/business/fulfilment-availability")
			    .access(permissionAccess(
			        staffRepository,
			        "MANAGE_BUSINESS_SETTINGS",
			        "OWNER", "ADMIN", "BAKER",
			        "ORDER_TAKING", "DELIVERY"))

			    // Owner-only pages and APIs
			    .requestMatchers(
			        "/h2-console/**",
			        "/owner", "/owner/**")
			    .hasRole("OWNER")

			    // Assigned customer inquiries
			    .requestMatchers(
			        "/staff/api/inquiries",
			        "/staff/api/inquiries/**")
			    .access(permissionAccess(
			        staffRepository,
			        "RESPOND_INQUIRIES",
			        "BAKER", "ORDER_TAKING",
			        "DELIVERY", "ADMIN"))

			    // Baker inquiries
			    .requestMatchers("/baker/inquiries")
			    .access(permissionAccess(
			        staffRepository,
			        "RESPOND_INQUIRIES", "BAKER"))

			    // Baker preparation management
			    .requestMatchers("/baker", "/baker/**")
			    .access(permissionAccess(
			        staffRepository,
			        "MANAGE_PREPARATION", "BAKER"))

			    // Order-taking payment status
			    .requestMatchers("/staff/api/payment-status")
			    .access(permissionAccess(
			        staffRepository,
			        "MANAGE_ORDERS", "ORDER_TAKING"))

			    // Order-taking inquiries
			    .requestMatchers("/order-taking/inquiries")
			    .access(permissionAccess(
			        staffRepository,
			        "RESPOND_INQUIRIES", "ORDER_TAKING"))

			    // Order-taking dashboard
			    .requestMatchers(
			        org.springframework.http.HttpMethod.GET,
			        "/order-taking")
			    .hasRole("ORDER_TAKING")

			    // Order-taking management
			    .requestMatchers("/order-taking/**")
			    .access(permissionAccess(
			        staffRepository,
			        "MANAGE_ORDERS", "ORDER_TAKING"))

			    // Delivery inquiries
			    .requestMatchers("/delivery/inquiries")
			    .access(permissionAccess(
			        staffRepository,
			        "RESPOND_INQUIRIES", "DELIVERY"))

			    // Delivery dashboard
			    .requestMatchers(
			        org.springframework.http.HttpMethod.GET,
			        "/delivery")
			    .hasRole("DELIVERY")

			    // Delivery management
			    .requestMatchers("/delivery/**")
			    .access(permissionAccess(
			        staffRepository,
			        "MANAGE_DELIVERY", "DELIVERY"))

			    // Registered customer pages and APIs
			    .requestMatchers(
			            "/customer",
			            "/customer/**",
			            "/write-review",
			            "/my-reviews",
			            "/ask-question",
			            "/track-inquiry")
			    .hasRole("CUSTOMER")

			    // All remaining requests require authentication
			    .anyRequest().authenticated())

				// H2 CONSOLE
				.csrf(csrf -> csrf.ignoringRequestMatchers("/h2-console/**"))

				.headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))

				//
				// LOGIN
				//

				.formLogin(form -> form

						.loginPage("/login")

						.successHandler(roleBasedSuccessHandler(staffRepository))

						.failureHandler((request, response, exception) -> {

							String referer = request.getHeader("Referer");
							
							if (referer != null
							        && referer.contains("/order-taking-login")) {

							    response.sendRedirect("/order-taking-login?error");

							    return;
							}

							if (referer != null
							        && referer.contains("/delivery-login")) {

							    response.sendRedirect("/delivery-login?error");

							    return;
							}

							// BAKER LOGIN FAILURE
							if (referer != null && referer.contains("/baker-login")) {

								response.sendRedirect("/baker-login?error");

								return;
							}

							// OWNER LOGIN FAILURE
							if (referer != null && referer.contains("/owner-login")) {

								response.sendRedirect("/owner-login?error");

								return;
							}

							// CUSTOMER LOGIN FAILURE
							response.sendRedirect("/login?error");
						})

						.permitAll())

				//
				// LOGOUT
				//

				.logout(logout -> logout

						.logoutUrl("/logout")

						.logoutSuccessHandler((request, response, authentication) -> {

							// BAKER LOGOUT
							if (authentication != null && authentication.getAuthorities().stream()
									.anyMatch(authority -> authority.getAuthority().equals("ROLE_BAKER"))) {

								response.sendRedirect("/baker-login?logout");

								return;
							}

							// OWNER LOGOUT
							if (authentication != null && authentication.getAuthorities().stream()
									.anyMatch(authority -> authority.getAuthority().equals("ROLE_OWNER"))) {

								response.sendRedirect("/owner-login?logout");

								return;
							}
							
							if (authentication != null
							        && authentication.getAuthorities().stream()
							            .anyMatch(authority ->
							                authority.getAuthority()
							                    .equals("ROLE_ORDER_TAKING"))) {

							    response.sendRedirect("/order-taking-login?logout");

							    return;
							}

							if (authentication != null
							        && authentication.getAuthorities().stream()
							            .anyMatch(authority ->
							                authority.getAuthority()
							                    .equals("ROLE_DELIVERY"))) {

							    response.sendRedirect("/delivery-login?logout");

							    return;
							}

							// CUSTOMER LOGOUT
							response.sendRedirect("/login?logout");
						})

						.permitAll());

		return http.build();
	}

	/**
	 * Redirects an authenticated user to the correct dashboard according to their
	 * assigned role.
	 *
	 * @return authentication success handler
	 */
	@Bean
	AuthenticationSuccessHandler roleBasedSuccessHandler(
	        StaffRepository staffRepository) {

		return new AuthenticationSuccessHandler() {

			@Override
			public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
					Authentication authentication) throws IOException, ServletException {

				var roles = AuthorityUtils.authorityListToSet(authentication.getAuthorities());
				
				if (!roles.contains("ROLE_CUSTOMER")) {

				    staffRepository.findByEmailIgnoreCase(
				                authentication.getName())
				            .filter(Staff::isActive)
				            .ifPresent(member ->
				                request.getSession(true).setAttribute(
				                    StaffAccessFilter.SESSION_STAMP,
				                    StaffAccessFilter.securityStamp(member)));
				}

				// OWNER
				if (roles.contains("ROLE_OWNER")) {

					response.sendRedirect("/owner");

					return;
				}

				// BAKER
				if (roles.contains("ROLE_BAKER")) {

					response.sendRedirect("/baker");

					return;
				}
				
				// ORDER-TAKING STAFF
				if (roles.contains("ROLE_ORDER_TAKING")) {

				    response.sendRedirect("/order-taking");

				    return;
				}

				// DELIVERY STAFF
				if (roles.contains("ROLE_DELIVERY")) {

				    response.sendRedirect("/delivery");

				    return;
				}

				// CUSTOMER
				if (roles.contains("ROLE_CUSTOMER")) {

					response.sendRedirect("/customer");

					return;
				}

				// FALLBACK
				response.sendRedirect("/");
			}
		};
	}

	/**
	 * Creates an authorization rule that checks the staff member's current role,
	 * activation and assigned permission.
	 *
	 * Permissions are retrieved from the database to ensure changes are enforced on
	 * subsequent protected requests.
	 *
	 * @param repository staff repository
	 * @param permission required permission
	 * @param roles      permitted staff roles
	 * @return permission-based authorization manager
	 */
	private org.springframework.security.authorization.AuthorizationManager<org.springframework.security.web.access.intercept.RequestAuthorizationContext> permissionAccess(
			StaffRepository repository, String permission, String... roles) {

		java.util.Set<String> permittedRoles = java.util.Set.of(roles);

		return (authentication, context) -> {

			Authentication auth = authentication.get();

			if (auth == null || !auth.isAuthenticated()) {

				return new org.springframework.security.authorization.AuthorizationDecision(false);
			}

			boolean allowed = repository.findByEmailIgnoreCase(auth.getName()).filter(Staff::isActive)
					.filter(member -> member.getRole() != null
							&& permittedRoles.contains(member.getRole().toUpperCase(java.util.Locale.ROOT)))
					.filter(member -> auth.getAuthorities().stream()
							.anyMatch(authority -> authority.getAuthority()
									.equals("ROLE_" + member.getRole().toUpperCase(java.util.Locale.ROOT))))
					.filter(member -> member.hasPermission(permission)).isPresent();

			return new org.springframework.security.authorization.AuthorizationDecision(allowed);
		};
	}
}
