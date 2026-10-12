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

import org.springframework.security.provisioning.InMemoryUserDetailsManager;

import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Configuration
public class SecurityConfig {


    // =============================================================
    // DEMO USERS
    // =============================================================

    @Bean
    UserDetailsService userDetailsService() {

        UserDetails customer = User
                .withUsername("customer@cookiegram.com")
                .password("{noop}Customer123!")
                .roles("CUSTOMER")
                .build();


        UserDetails owner = User
                .withUsername("owner@cookiegram.com")
                .password("{noop}Owner123!")
                .roles("OWNER")
                .build();


        UserDetails baker = User
                .withUsername("baker@cookiegram.com")
                .password("{noop}Baker123!")
                .roles("BAKER")
                .build();


        return new InMemoryUserDetailsManager(
                customer,
                owner,
                baker
        );
    }


    // =============================================================
    // SECURITY
    // =============================================================

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http)
            throws Exception {

        http

            .authorizeHttpRequests(auth -> auth


                // =================================================
                // PUBLIC PAGES
                // =================================================

                .requestMatchers(
                    "/",
                    "/login",
                    "/owner-login",
                    "/baker-login",
                    "/register",
                    "/forgot-password",


                    // CUSTOMER / GUEST ORDER FLOW
                    "/cookie-details",
                    "/cart",
                    "/pickup-delivery",
                    "/customer-information",
                    "/order-review",
                    "/order-confirmation",


                    // STATIC FILES
                    "/css/**",
                    "/js/**",
                    "/images/**",
                    
                    // DATABASE
                    "/h2-console/**"
                )
                .permitAll()


                // =================================================
                // OWNER ONLY
                // =================================================

                .requestMatchers(
                    "/owner",
                    "/owner/**"
                )
                .hasRole("OWNER")


                // =================================================
                // BAKER ONLY
                // =================================================

                .requestMatchers(
                    "/baker",
                    "/baker/**"
                )
                .hasRole("BAKER")


                // =================================================
                // CUSTOMER ONLY
                // =================================================

                .requestMatchers(
                    "/customer",
                    "/customer/**"
                )
                .hasRole("CUSTOMER")


                // =================================================
                // EVERYTHING ELSE
                // =================================================

                .anyRequest()
                .authenticated()
            )
            
            // H2 CONSOLE
            .csrf(csrf -> csrf
                .ignoringRequestMatchers("/h2-console/**")
            )

            .headers(headers -> headers
                .frameOptions(frame -> frame.sameOrigin())
            )


            // =====================================================
            // LOGIN
            // =====================================================

            .formLogin(form -> form

                .loginPage("/login")

                .successHandler(
                    roleBasedSuccessHandler()
                )

                .failureHandler(
                    (request, response, exception) -> {

                        String referer =
                            request.getHeader("Referer");


                        // BAKER LOGIN FAILURE
                        if (referer != null &&
                            referer.contains("/baker-login")) {

                            response.sendRedirect(
                                "/baker-login?error"
                            );

                            return;
                        }


                        // OWNER LOGIN FAILURE
                        if (referer != null &&
                            referer.contains("/owner-login")) {

                            response.sendRedirect(
                                "/owner-login?error"
                            );

                            return;
                        }


                        // CUSTOMER LOGIN FAILURE
                        response.sendRedirect(
                            "/login?error"
                        );
                    }
                )

                .permitAll()
            )


            // =====================================================
            // LOGOUT
            // =====================================================

            .logout(logout -> logout

                .logoutUrl("/logout")

                .logoutSuccessHandler(
                    (request, response, authentication) -> {


                        // BAKER LOGOUT
                        if (authentication != null &&
                            authentication
                                .getAuthorities()
                                .stream()
                                .anyMatch(authority ->
                                    authority
                                        .getAuthority()
                                        .equals("ROLE_BAKER"))) {

                            response.sendRedirect(
                                "/baker-login?logout"
                            );

                            return;
                        }


                        // OWNER LOGOUT
                        if (authentication != null &&
                            authentication
                                .getAuthorities()
                                .stream()
                                .anyMatch(authority ->
                                    authority
                                        .getAuthority()
                                        .equals("ROLE_OWNER"))) {

                            response.sendRedirect(
                                "/owner-login?logout"
                            );

                            return;
                        }


                        // CUSTOMER LOGOUT
                        response.sendRedirect(
                            "/login?logout"
                        );
                    }
                )

                .permitAll()
            );


        return http.build();
    }


    // =============================================================
    // ROLE-BASED SUCCESS REDIRECTION
    // =============================================================

    @Bean
    AuthenticationSuccessHandler roleBasedSuccessHandler() {

        return new AuthenticationSuccessHandler() {

            @Override
            public void onAuthenticationSuccess(
                    HttpServletRequest request,
                    HttpServletResponse response,
                    Authentication authentication)
                    throws IOException, ServletException {


                var roles =
                    AuthorityUtils.authorityListToSet(
                        authentication.getAuthorities()
                    );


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