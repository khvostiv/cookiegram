package com.cookiegram.config;

import java.io.IOException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import com.cookiegram.repository.StaffRepository;

/**
 * Rejects stale staff sessions after account deactivation or role
 * changes.
 */
public class StaffAccessFilter extends OncePerRequestFilter {
	private final StaffRepository staff;

	public StaffAccessFilter(StaffRepository staff) {
		this.staff = staff;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		Authentication a = SecurityContextHolder.getContext().getAuthentication();
		if (a != null && a.isAuthenticated()
				&& a.getAuthorities().stream()
						.anyMatch(x -> java.util.Set
								.of("ROLE_OWNER", "ROLE_BAKER", "ROLE_ADMIN", "ROLE_ORDER_TAKING", "ROLE_DELIVERY")
								.contains(x.getAuthority()))) {
			boolean allowed = staff.findByEmailIgnoreCase(a.getName())
					.filter(s -> s.isActive() && a.getAuthorities().stream().anyMatch(
							x -> x.getAuthority().equals("ROLE_" + s.getRole().toUpperCase(java.util.Locale.ROOT))))
					.isPresent();
			if (!allowed) {
				SecurityContextHolder.clearContext();
				var session = request.getSession(false);
				if (session != null)
					session.invalidate();
				response.sendError(403);
				return;
			}
		}
		chain.doFilter(request, response);
	}
}
