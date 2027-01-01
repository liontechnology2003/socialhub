package com.socialhub.messaging.listener;

import com.socialhub.messaging.client.PresenceClient;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/**
 * Tracks STOMP session connect/disconnect events to maintain user presence.
 * Handles multi-session scenarios by maintaining a session count per user.
 */
@Component
public class PresenceSessionListener {

    private static final Logger log = LoggerFactory.getLogger(PresenceSessionListener.class);

    private final PresenceClient presenceClient;
    private final Map<UUID, Integer> sessionCounts = new ConcurrentHashMap<>();

    public PresenceSessionListener(PresenceClient presenceClient) {
        this.presenceClient = presenceClient;
    }

    @EventListener
    public void handleSessionConnect(SessionConnectEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String userIdStr = accessor.getUser() != null ? accessor.getUser().getName() : null;
        if (userIdStr == null) {
            return;
        }
        UUID userId = UUID.fromString(userIdStr);

        int newCount = sessionCounts.merge(userId, 1, Integer::sum);
        if (newCount == 1) {
            // First session for this user - mark online
            presenceClient.setOnline(userId, true);
            log.debug("User {} came online (session count: {})", userId, newCount);
        } else {
            log.debug("User {} additional session (session count: {})", userId, newCount);
        }
    }

    @EventListener
    public void handleSessionDisconnect(SessionDisconnectEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String userIdStr = accessor.getUser() != null ? accessor.getUser().getName() : null;
        if (userIdStr == null) {
            return;
        }
        UUID userId = UUID.fromString(userIdStr);

        Integer newCount = sessionCounts.compute(userId, (k, v) -> {
            if (v == null || v <= 1) {
                return null;
            }
            return v - 1;
        });

        if (newCount == null) {
            // Last session ended - mark offline
            sessionCounts.remove(userId);
            presenceClient.setOnline(userId, false);
            log.debug("User {} went offline", userId);
        } else {
            log.debug("User {} session ended (remaining sessions: {})", userId, newCount);
        }
    }
}