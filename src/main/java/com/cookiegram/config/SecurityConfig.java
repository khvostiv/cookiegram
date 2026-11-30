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

@Configuration
public class SecurityConfig {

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

	//
	// SECURITY
	//

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {

		http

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
								"/h2-console/**")
						.permitAll()

						//
						// OWNER ONLY
						//

						.requestMatchers("/owner", "/owner/**").hasRole("OWNER")

						//
						// BAKER ONLY
						//

						.requestMatchers("/baker", "/baker/**").hasRole("BAKER")

						//
						// CUSTOMER ONLY
						//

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

	//
	// ROLE-BASED SUCCESS REDIRECTION
	//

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
