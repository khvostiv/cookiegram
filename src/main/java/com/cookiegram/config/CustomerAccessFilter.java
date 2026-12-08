package com.cookiegram.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import com.cookiegram.model.Customer;
import com.cookiegram.repository.CustomerRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

// Rejects authenticated customer sessions after a credential change.
public final class CustomerAccessFilter extends OncePerRequestFilter {
    public static final String SESSION_STAMP = "cookiegram.customer.securityStamp";
    private final CustomerRepository customers;

    public CustomerAccessFilter(CustomerRepository customers) {
        this.customers = customers;
    }

    public static String securityStamp(Customer customer) {
        try {
            String source = customer.getId() + ":" + customer.getEmail() + ":" + customer.getPassword();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(source.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Session verification unavailable.", ex);
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_CUSTOMER".equals(a.getAuthority()))) {
            var session = request.getSession(false);
            Object stamp = session == null ? null : session.getAttribute(SESSION_STAMP);
            boolean valid = stamp instanceof String && customers.findByEmailIgnoreCase(auth.getName())
                    .map(CustomerAccessFilter::securityStamp).filter(stamp::equals).isPresent();
            if (!valid) {
                SecurityContextHolder.clearContext();
                if (session != null) session.invalidate();
                String path = request.getRequestURI().substring(request.getContextPath().length());
                if (stamp == null) {
                    response.sendError(HttpServletResponse.SC_FORBIDDEN);
                } else if ("GET".equals(request.getMethod()) && !path.contains("/api/")) {
                    response.sendRedirect(request.getContextPath() + "/login?sessionExpired");
                } else {
                    response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                }
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
