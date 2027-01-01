package com.socialhub.messaging.client;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Provides the current user's Authorization header for service-to-service calls.
 * HTTP requests read the servlet header; STOMP handlers set a thread-local override.
 */
public final class CurrentBearerToken {

    private static final ThreadLocal<String> OVERRIDE = new ThreadLocal<>();

    private CurrentBearerToken() {}

    public static String get() {
        String override = OVERRIDE.get();
        if (override != null && !override.isBlank()) {
            return override;
        }
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest request = attrs.getRequest();
            String header = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (header != null && !header.isBlank()) {
                return header;
            }
        }
        return null;
    }

    /** Sets the bearer header for calls made outside an HTTP request (e.g. STOMP frames). */
    public static void set(String authorization) {
        if (authorization == null || authorization.isBlank()) {
            OVERRIDE.remove();
        } else {
            OVERRIDE.set(authorization);
        }
    }

    public static void clear() {
        OVERRIDE.remove();
    }
}
