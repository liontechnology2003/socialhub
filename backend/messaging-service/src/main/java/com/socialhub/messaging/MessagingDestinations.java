package com.socialhub.messaging;

import java.util.UUID;

/**
 * STOMP destination helpers.
 *
 * <p>Clients subscribe to the logical {@code /user/queue/messages} and
 * {@code /user/queue/messages.ack} destinations. Because RabbitMQ's STOMP
 * broker does not understand Spring's {@code /user/{user}/...} internal
 * format, {@code JwtHandshakeInterceptor} maps those subscriptions to the
 * per-user broker topics below and the server publishes directly to them.
 */
public final class MessagingDestinations {

    public static final String USER_MESSAGES_SUBSCRIPTION = "/user/queue/messages";
    public static final String USER_ACK_SUBSCRIPTION = "/user/queue/messages.ack";
    public static final String USER_TOPIC_PREFIX = "/topic/user.";

    private MessagingDestinations() {}

    public static String userMessages(UUID userId) {
        return USER_TOPIC_PREFIX + userId + ".messages";
    }

    public static String userAck(UUID userId) {
        return USER_TOPIC_PREFIX + userId + ".messages.ack";
    }
}
