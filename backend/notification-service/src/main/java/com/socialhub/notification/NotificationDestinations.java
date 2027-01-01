package com.socialhub.notification;

import java.util.UUID;

/**
 * STOMP destination helpers for notifications.
 *
 * <p>Clients subscribe to the logical {@code /user/queue/notifications} destination.
 * Because RabbitMQ's STOMP broker does not understand Spring's {@code /user/{user}/...}
 * internal format, {@code JwtHandshakeInterceptor} maps those subscriptions to the
 * per-user broker topics below and the server publishes directly to them.
 */
public final class NotificationDestinations {

    public static final String USER_NOTIFICATIONS_SUBSCRIPTION = "/user/queue/notifications";
    public static final String USER_NOTIFICATIONS_ACK_SUBSCRIPTION = "/user/queue/notifications.ack";
    public static final String USER_TOPIC_PREFIX = "/topic/user.";

    private NotificationDestinations() {}

    public static String userNotifications(UUID userId) {
        return USER_TOPIC_PREFIX + userId + ".notifications";
    }

    public static String userNotificationsAck(UUID userId) {
        return USER_TOPIC_PREFIX + userId + ".notifications.ack";
    }
}