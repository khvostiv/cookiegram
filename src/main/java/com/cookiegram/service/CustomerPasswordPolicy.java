package com.cookiegram.service;

import java.nio.charset.StandardCharsets;

public final class CustomerPasswordPolicy {
	private CustomerPasswordPolicy() {
	}

	public static String validate(String password) {
		if (password == null || password.isBlank() || password.length() < 6
				|| password.getBytes(StandardCharsets.UTF_8).length > 72) {
			throw new IllegalArgumentException(
					"Password must be at least 6 characters and no more than 72 UTF-8 bytes.");
		}

		return password;
	}
}