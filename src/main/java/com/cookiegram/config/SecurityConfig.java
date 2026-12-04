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
 * Configures authentication, authorization, login, logout,
 * password encoding, and role-based access for CookieGram.
 *
 * Customer and staff accounts are loaded from the database,
 * while protected pages are restricted according to user roles.
 */
@Configuration
public class SecurityConfig {

	/**
	 * Provides the password encoder used to securely store
	 * and verify account passwords.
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
	 * Defines public pages, role-based access for Owner,
	 * Baker, and Customer pages, login handling, logout handling,
	 * and H2 console access.
	 *
	 * @param http Spring Security HTTP configuration
	 * @return configured security filter chain
	 * @throws Exception if the security configuration cannot be created
	 */
	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, StaffRepository staffRepository) throws Exception {

		http
                .addFilterBefore(new StaffAccessFilter(staffRepository), org.springframework.security.web.access.intercept.AuthorizationFilter.class)
				.authorizeHttpRequests(auth -> auth

						//
						// PUBLIC PAGES
						//

						.requestMatchers("/", "/login", "/owner-login", "/baker-login", "/register", "/forgot-password",

								// CUSTOMER / GUEST ORDER FLOW
								"/cookie-details", "/cart", "/pickup-delivery", "/customer-information",
								"/order-review",

								// NEW PAYMENT PAGE
								"/payment/**", "/error",

								"/order-confirmation",

								// ALLOW GUEST ORDER SUBMISSION
								"/guest/order", "/gift-recipient",

								// STATIC FILES
								"/css/**", "/js/**", "/images/**", "/cookie-details.js",

								// DATABASE
								
						
								// Public business information
								"/api/business/status",
								"/api/business/hours",
								"/api/business/fulfilment-availability",
								"/api/business/information",
								
								// Public promotions
								"/api/promotions",
								"/api/promotions/price/**")
								.permitAll()

						//
						// OWNER ONLY
						//

						.requestMatchers(org.springframework.http.HttpMethod.GET, "/api/faqs", "/api/reviews", "/guest/api/csrf", "/guest/api/orders/details").permitAll()

                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/guest/api/orders/cancel", "/guest/api/orders/change").permitAll()
                        .requestMatchers("/h2-console/**", "/owner", "/owner/**").hasRole("OWNER")

						//
						// BAKER ONLY
						//

						.requestMatchers("/baker", "/baker/**").hasRole("BAKER")

						//
						// CUSTOMER ONLY
						//

						 .requestMatchers("/staff/api/payment-status").hasRole("ORDER_TAKING")
                        .requestMatchers("/staff/api/inquiries", "/staff/api/inquiries/**").hasAnyRole("BAKER", "ORDER_TAKING", "DELIVERY", "ADMIN")
                        .requestMatchers("/customer", "/customer/**").hasRole("CUSTOMER")

						//
						// EVERYTHING ELSE
						//

						.anyRequest().authenticated())

				// H2 CONSOLE
				.csrf(csrf -> csrf.ignoringRequestMatchers("/h2-console/**"))

				.headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))

				//
				// LOGIN
				//

				.formLogin(form -> form

						.loginPage("/login")

						.successHandler(roleBasedSuccessHandler())

						.failureHandler((request, response, exception) -> {

							String referer = request.getHeader("Referer");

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

							// CUSTOMER LOGOUT
							response.sendRedirect("/login?logout");
						})

						.permitAll());

		return http.build();
	}

	/**
	 * Redirects an authenticated user to the correct dashboard
	 * according to their assigned role.
	 *
	 * @return authentication success handler
	 */
	@Bean
	AuthenticationSuccessHandler roleBasedSuccessHandler() {

		return new AuthenticationSuccessHandler() {

			@Override
			public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
					Authentication authentication) throws IOException, ServletException {

				var roles = AuthorityUtils.authorityListToSet(authentication.getAuthorities());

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
}
