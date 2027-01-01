package com.socialhub.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.socialhub.notification.interceptor.JwtHandshakeInterceptor;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.oauth2.jwt.JwtDecoder;

class NotificationStompSubscriptionTests {

    private JwtHandshakeInterceptor interceptor;

    @BeforeEach
    void setUp() {
        interceptor = new JwtHandshakeInterceptor(mock(JwtDecoder.class));
    }

    @Test
    void rewritesLogicalUserQueuesToPerUserTopicsAndBlocksCrossUserTopics() {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();

        Message<?> notifications = subscribe(alice, "/user/queue/notifications");
        Message<?> rewrittenNotifications = interceptor.preSend(notifications, mock(MessageChannel.class));
        assertThat(StompHeaderAccessor.wrap(rewrittenNotifications).getDestination())
                .isEqualTo("/topic/user." + alice + ".notifications");

        Message<?> acks = subscribe(alice, "/user/queue/notifications.ack");
        Message<?> rewrittenAcks = interceptor.preSend(acks, mock(MessageChannel.class));
        assertThat(StompHeaderAccessor.wrap(rewrittenAcks).getDestination())
                .isEqualTo("/topic/user." + alice + ".notifications.ack");

        assertThatThrownBy(() -> interceptor.preSend(
                        subscribe(alice, "/topic/user." + bob + ".notifications"),
                        mock(MessageChannel.class)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Not authorized");

        assertThatThrownBy(() -> interceptor.preSend(
                        subscribe(alice, "/user/queue/unknown"),
                        mock(MessageChannel.class)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid user subscription");
    }

    private static Message<byte[]> subscribe(UUID userId, String destination) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setUser(new JwtHandshakeInterceptor.StompPrincipal(userId.toString(), "alice"));
        accessor.setDestination(destination);
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
