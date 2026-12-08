package com.cookiegram.service;

import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

// Fixed-window limiter for a single running application instance.
public final class PasswordResetRateLimiter {
    private static final long WINDOW = Duration.ofMinutes(15).toNanos();
    private static final int IP_LIMIT = 10;
    private static final int EMAIL_LIMIT = 3;
    private static final int MAX_KEYS = 10_000;
    private final Map<String, Counter> counters = new HashMap<>();

    private record Counter(long start, int count) { }

    public synchronized boolean allow(String address, String email) {
        if (email == null || email.isBlank() || email.length() > 255) return false;
        long now = System.nanoTime();
        counters.entrySet().removeIf(e -> now - e.getValue().start() >= WINDOW);
        String ipKey = "ip:" + address;
        String emailKey = "email:" + email.trim().toLowerCase(Locale.ROOT);
        Counter ip = counters.getOrDefault(ipKey, new Counter(now, 0));
        if (ip.count() >= IP_LIMIT) return false;
        if (!counters.containsKey(ipKey) && counters.size() >= MAX_KEYS) return false;
        counters.put(ipKey, new Counter(ip.start(), ip.count() + 1));
        Counter account = counters.getOrDefault(emailKey, new Counter(now, 0));
        if (account.count() >= EMAIL_LIMIT) return false;
        if (!counters.containsKey(emailKey) && counters.size() >= MAX_KEYS) return false;
        counters.put(emailKey, new Counter(account.start(), account.count() + 1));
        return true;
    }
}
