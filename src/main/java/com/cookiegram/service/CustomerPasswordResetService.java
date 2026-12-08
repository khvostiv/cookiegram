package com.cookiegram.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.cookiegram.model.Customer;
import com.cookiegram.model.CustomerPasswordResetToken;
import com.cookiegram.repository.CustomerRepository;
import com.cookiegram.repository.CustomerPasswordResetTokenRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CustomerPasswordResetService {

	private final CustomerRepository customerRepository;
	private final CustomerPasswordResetTokenRepository tokenRepository;
	private final PasswordEncoder passwordEncoder;
	private final ObjectProvider<JavaMailSender> mailSenderProvider;

	private static final SecureRandom RANDOM = new SecureRandom();
	private static final Duration TOKEN_EXPIRY = Duration.ofMinutes(30);
	private static final Duration REQUEST_COOLDOWN = Duration.ofMinutes(2);

	@Value("${app.base-url:http://localhost:8080}")
	private String baseUrl;

	@Value("${app.mail.from:}")
	private String senderEmail;

	@Transactional
	public void requestPasswordReset(String email) {
		if (email == null || email.isBlank() || email.length() > 255) {
			return;
		}

		var customerOptional = customerRepository.findByEmailForUpdate(email.trim().toLowerCase(Locale.ROOT));

		// Do not reveal whether the email is registered.
		if (customerOptional.isEmpty()) {
			return;
		}

		Customer customer = customerOptional.get();
		Instant now = Instant.now();

		var latestRequest = tokenRepository.findTopByCustomerIdOrderByCreatedAtDesc(customer.getId());

		if (latestRequest.isPresent() && latestRequest.get().getCreatedAt().isAfter(now.minus(REQUEST_COOLDOWN))) {
			return;
		}

		// The application can start without SMTP, but reset emails require a configured sender.
		JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
		if (mailSender == null || senderEmail == null || senderEmail.isBlank()) {
			throw new IllegalStateException("Email sender is not configured.");
		}

		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);

		String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

		var previousTokens = tokenRepository.findByCustomerIdAndUsedFalse(customer.getId());

		previousTokens.forEach(token -> token.setUsed(true));
		tokenRepository.saveAll(previousTokens);

		CustomerPasswordResetToken resetToken = new CustomerPasswordResetToken();
		resetToken.setCustomer(customer);
		resetToken.setTokenHash(hashToken(rawToken));
		resetToken.setCreatedAt(now);
		resetToken.setExpiresAt(now.plus(TOKEN_EXPIRY));
		resetToken.setUsed(false);
		tokenRepository.save(resetToken);

		String resetLink = baseUrl.replaceAll("/+$", "") + "/reset-password?token=" + rawToken;

		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(senderEmail);
		message.setTo(customer.getEmail());
		message.setSubject("CookieGram - Reset Your Password");
		message.setText("Hello!\n\n" + "We received a request to reset your CookieGram password.\n\n"
				+ "Use this link to create a new password:\n\n" + resetLink
				+ "\n\nThis link expires in 30 minutes and can only be used once.\n\n"
				+ "If you didn't request this reset, you can ignore this email.\n\n" + "CookieGram Team");

		mailSender.send(message);
	}

	@Transactional(readOnly = true)
	public boolean isValidToken(String rawToken) {
		if (!isValidFormat(rawToken)) {
			return false;
		}

		return tokenRepository.findByTokenHash(hashToken(rawToken)).filter(token -> !token.isUsed())
				.filter(token -> Instant.now().isBefore(token.getExpiresAt())).isPresent();
	}

	@Transactional
	public void resetPassword(String rawToken, String newPassword) {
		if (!isValidFormat(rawToken)) {
			throw new IllegalArgumentException("Reset link is invalid or expired.");
		}

		CustomerPasswordPolicy.validate(newPassword);

		String tokenHash = hashToken(rawToken);
		Long customerId = tokenRepository.findCustomerIdByTokenHash(tokenHash)
				.orElseThrow(() -> new IllegalArgumentException("Reset link is invalid or expired."));
		Customer customer = customerRepository.findByIdForUpdate(customerId)
				.orElseThrow(() -> new IllegalArgumentException("Reset link is invalid or expired."));
		// Lock customer first, then token, consistently with other password operations.
		tokenRepository.findByHashForUpdate(tokenHash)
				.filter(t -> !t.isUsed()).filter(t -> Instant.now().isBefore(t.getExpiresAt()))
				.orElseThrow(() -> new IllegalArgumentException("Reset link is invalid or expired."));
		customer.setPassword(passwordEncoder.encode(newPassword));
		customerRepository.save(customer);

		var activeTokens = tokenRepository.findByCustomerIdAndUsedFalse(customer.getId());

		activeTokens.forEach(t -> t.setUsed(true));
		tokenRepository.saveAll(activeTokens);
	}

	private boolean isValidFormat(String token) {
		return token != null && token.matches("[A-Za-z0-9_-]{43}");
	}

	private String hashToken(String token) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] hash = digest.digest(token.getBytes(StandardCharsets.US_ASCII));
			return HexFormat.of().formatHex(hash);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("Token hashing is unavailable.", e);
		}
	}
}
