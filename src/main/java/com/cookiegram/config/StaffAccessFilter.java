package com.cookiegram.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.cookiegram.model.Staff;
import com.cookiegram.repository.StaffRepository;

/**
 * Protects authenticated staff sessions following
 * account deactivation, role changes, password changes
 * and login email changes.
 *
 * @author Harleen Kaur
 */
public class StaffAccessFilter extends OncePerRequestFilter {

    public static final String SESSION_STAMP =
            "cookiegram.staff.securityStamp";

    private final StaffRepository staff;

    public StaffAccessFilter(StaffRepository staff) {

        this.staff = staff;
    }

    /**
     * Creates a server-side account security fingerprint.
     *
     * @param member authenticated staff account
     * @return account security fingerprint
     */
    public static String securityStamp(Staff member) {

        try {

            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            String source =
                    member.getId() + ":"
                    + member.getEmail() + ":"
                    + member.getRole() + ":"
                    + member.getPassword();

            return HexFormat.of().formatHex(
                    digest.digest(
                        source.getBytes(
                            StandardCharsets.UTF_8)));

        } catch (NoSuchAlgorithmException ex) {

            throw new IllegalStateException(
                    "Session verification unavailable.");
        }
    }

    /**
     * Verifies staff accounts before protected requests.
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain)
            throws ServletException, IOException {

        Authentication authentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        if (authentication != null
                && authentication.isAuthenticated()
                && authentication.getAuthorities().stream()
                    .anyMatch(authority ->
                        Set.of(
                            "ROLE_OWNER",
                            "ROLE_BAKER",
                            "ROLE_ADMIN",
                            "ROLE_ORDER_TAKING",
                            "ROLE_DELIVERY")
                        .contains(authority.getAuthority()))) {

            var session = request.getSession(false);

            String stamp = session == null
                    ? null
                    : (String) session.getAttribute(
                            SESSION_STAMP);

            boolean allowed =
                    staff.findByEmailIgnoreCase(
                                authentication.getName())
                        .filter(Staff::isActive)
                        .filter(s ->
                            authentication.getAuthorities()
                                .stream()
                                .anyMatch(a ->
                                    a.getAuthority().equals(
                                        "ROLE_" + s.getRole()
                                            .toUpperCase(
                                                Locale.ROOT))))
                        .filter(s ->
                            securityStamp(s).equals(stamp))
                        .isPresent();

            if (!allowed) {

                SecurityContextHolder.clearContext();

                if (session != null) {

                    session.invalidate();
                }

                response.sendError(403);

                return;
            }
        }

        chain.doFilter(request, response);
    }
}