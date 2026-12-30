package com.socialhub.auth.service;

import com.socialhub.auth.config.AuthProperties;
import com.socialhub.platform.common.web.ApiException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** In-memory fixed-window rate limiter for sensitive auth operations (FR-01.10). */
@Component
public class AuthRateLimiter {

    private final AuthProperties properties;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public AuthRateLimiter(AuthProperties properties) {
        this.properties = properties;
    }

    public void check(String action, String clientKey) {
        AuthProperties.RateLimit config = properties.getRateLimit();
        if (!config.isEnabled()) {
            return;
        }
        int windowSeconds = Math.max(1, config.getWindowSeconds());
        long currentWindow = System.currentTimeMillis() / (windowSeconds * 1000L);
        int maxRequests = Math.max(1, config.getMaxRequests());
        if (windows.size() > 10_000) {
            windows.entrySet().removeIf(entry -> entry.getValue().windowId() < currentWindow);
        }
        String key = action + ":" + clientKey;
        AtomicBoolean exceeded = new AtomicBoolean(false);
        windows.compute(key, (ignored, existing) -> {
            if (existing == null || existing.windowId() != currentWindow) {
                return new Window(currentWindow, 1);
            }
            int next = existing.count() + 1;
            if (next > maxRequests) {
                exceeded.set(true);
                return existing;
            }
            return new Window(currentWindow, next);
        });
        if (exceeded.get()) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "RATE_LIMIT_EXCEEDED",
                    "Too many requests. Please wait and try again.");
        }
    }

    private record Window(long windowId, int count) {}
}
