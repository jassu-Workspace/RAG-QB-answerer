package com.rag.service;

import com.rag.Config;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe sliding-window rate limiter per client IP.
 */
public class RateLimiter {
    private final Map<String, Deque<Long>> requestHistory = new ConcurrentHashMap<>();
    private static final long WINDOW_MS = 60_000L; // 1 minute
    private static final int MAX_TRACKED_CLIENTS = 10_000;

    public record RateLimitResult(
        boolean allowed,
        int limit,
        int remaining,
        long resetEpochSeconds
    ) {}

    public RateLimitResult check(String clientIp, String path) {
        if (!Config.RATE_LIMIT_ENABLED) {
            return new RateLimitResult(true, 1000, 1000, (System.currentTimeMillis() + WINDOW_MS) / 1000);
        }

        // Health endpoint is unlimited
        if (path.startsWith("/health")) {
            return new RateLimitResult(true, Integer.MAX_VALUE, Integer.MAX_VALUE, (System.currentTimeMillis() + WINDOW_MS) / 1000);
        }

        int limit = getLimitForPath(path);
        String key = clientIp + ":" + getRouteGroup(path);
        long now = System.currentTimeMillis();

        // Guard against unbounded memory growth
        if (!requestHistory.containsKey(key) && requestHistory.size() >= MAX_TRACKED_CLIENTS) {
            evictExpired(now);
            if (requestHistory.size() >= MAX_TRACKED_CLIENTS) {
                return new RateLimitResult(false, getLimitForPath(path), 0, (now + WINDOW_MS) / 1000);
            }
        }

        Deque<Long> timestamps = requestHistory.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            // Evict timestamps older than 60 seconds
            while (!timestamps.isEmpty() && now - timestamps.peekFirst() > WINDOW_MS) {
                timestamps.pollFirst();
            }

            int count = timestamps.size();
            long oldest = timestamps.isEmpty() ? now : timestamps.peekFirst();
            long resetEpoch = (oldest + WINDOW_MS) / 1000;

            if (count >= limit) {
                return new RateLimitResult(false, limit, 0, resetEpoch);
            }

            timestamps.addLast(now);
            int remaining = Math.max(0, limit - timestamps.size());
            return new RateLimitResult(true, limit, remaining, resetEpoch);
        }
    }

    private void evictExpired(long now) {
        requestHistory.entrySet().removeIf(e -> {
            Deque<Long> d = e.getValue();
            synchronized (d) {
                while (!d.isEmpty() && now - d.peekFirst() > WINDOW_MS) {
                    d.pollFirst();
                }
                return d.isEmpty();
            }
        });
    }

    private int getLimitForPath(String path) {
        if (path.startsWith("/upload")) return 10;
        if (path.startsWith("/query")) return Config.RATE_LIMIT_REQUESTS;
        if (path.startsWith("/documents")) return 120;
        return Config.RATE_LIMIT_REQUESTS;
    }

    private String getRouteGroup(String path) {
        if (path.startsWith("/upload")) return "upload";
        if (path.startsWith("/query")) return "query";
        if (path.startsWith("/documents")) return "documents";
        return "other";
    }
}
