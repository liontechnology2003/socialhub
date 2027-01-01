package com.socialhub.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.socialhub.messaging.interceptor.JwtHandshakeInterceptor;
import com.socialhub.messaging.repository.ConversationParticipantRepository;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

class StompSubscriptionAuthorizationTests {

    private final ConversationParticipantRepository participants =
            mock(ConversationParticipantRepository.class);
    private final JwtDecoder jwtDecoder = mock(JwtDecoder.class);
    private JwtHandshakeInterceptor interceptor;

    @BeforeEach
    void setUp() {
        interceptor = new JwtHandshakeInterceptor(jwtDecoder, participants);
    }

    @Test
    void connectAuthenticatesWithBearerTokenAndKeepsAuthorizationForInternalCalls() {
        UUID userId = UUID.randomUUID();
        String token = "signed-token";
        when(jwtDecoder.decode(token)).thenReturn(jwt(userId, token));

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setLeaveMutable(true);
        accessor.setSessionAttributes(new HashMap<>());
        accessor.setNativeHeader("Authorization", "Bearer " + token);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        interceptor.preSend(message, mock(org.springframework.messaging.MessageChannel.class));

        assertThat(accessor.getUser()).isInstanceOf(JwtHandshakeInterceptor.StompPrincipal.class);
        var principal = (JwtHandshakeInterceptor.StompPrincipal) accessor.getUser();
        assertThat(principal.userId()).isEqualTo(userId.toString());
        assertThat(principal.username()).isEqualTo("alice");
        assertThat(principal.authorization()).isEqualTo("Bearer " + token);
    }

    @Test
    void connectUsesHandshakeTokenWhenNoConnectHeaderIsPresent() {
        UUID userId = UUID.randomUUID();
        String token = "handshake-token";
        when(jwtDecoder.decode(token)).thenReturn(jwt(userId, token));
        Map<String, Object> session = new HashMap<>();
        session.put("jwt", jwt(userId, token));
        session.put("bearerToken", token);

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setLeaveMutable(true);
        accessor.setSessionAttributes(session);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        interceptor.preSend(message, mock(org.springframework.messaging.MessageChannel.class));

        var principal = (JwtHandshakeInterceptor.StompPrincipal) accessor.getUser();
        assertThat(principal.authorization()).isEqualTo("Bearer " + token);
    }

    @Test
    void subscribeToConversationTopicRequiresMembership() {
        UUID userId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        when(participants.existsByConversationIdAndUserId(conversationId, userId)).thenReturn(false);

        Message<byte[]> message = subscribeMessage(userId, "/topic/conversation." + conversationId);
        assertThatThrownBy(() -> interceptor.preSend(message, mock(org.springframework.messaging.MessageChannel.class)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not a participant");

        when(participants.existsByConversationIdAndUserId(conversationId, userId)).thenReturn(true);
        interceptor.preSend(subscribeMessage(userId, "/topic/conversation." + conversationId),
                mock(org.springframework.messaging.MessageChannel.class));
        interceptor.preSend(subscribeMessage(userId, "/topic/conversation." + conversationId + ".typing"),
                mock(org.springframework.messaging.MessageChannel.class));
        interceptor.preSend(subscribeMessage(userId, "/topic/conversation." + conversationId + ".read"),
                mock(org.springframework.messaging.MessageChannel.class));
    }

    @Test
    void subscribeRejectsUnknownConversationTopicShapeAndAnonymousUser() {
        UUID userId = UUID.randomUUID();
        assertThatThrownBy(() -> interceptor.preSend(
                        subscribeMessage(userId, "/topic/conversation.not-a-uuid"),
                        mock(org.springframework.messaging.MessageChannel.class)))
                .isInstanceOf(IllegalArgumentException.class);

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setLeaveMutable(true);
        accessor.setSessionAttributes(new HashMap<>());
        accessor.setDestination("/topic/conversation." + UUID.randomUUID());
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        assertThatThrownBy(() -> interceptor.preSend(message, mock(org.springframework.messaging.MessageChannel.class)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void subscribeToUserQueuesRewritesToOwnedBrokerTopics() {
        UUID userId = UUID.randomUUID();

        Message<?> messages = interceptor.preSend(
                subscribeMessage(userId, MessagingDestinations.USER_MESSAGES_SUBSCRIPTION),
                mock(org.springframework.messaging.MessageChannel.class));
        StompHeaderAccessor messagesAccessor =
                MessageHeaderAccessor.getAccessor(messages, StompHeaderAccessor.class);
        assertThat(messagesAccessor).isNotNull();
        assertThat(messagesAccessor.getDestination()).isEqualTo(MessagingDestinations.userMessages(userId));
        assertThat(messagesAccessor.getUser()).isNotNull();

        Message<?> ack = interceptor.preSend(
                subscribeMessage(userId, MessagingDestinations.USER_ACK_SUBSCRIPTION),
                mock(org.springframework.messaging.MessageChannel.class));
        StompHeaderAccessor ackAccessor = MessageHeaderAccessor.getAccessor(ack, StompHeaderAccessor.class);
        assertThat(ackAccessor).isNotNull();
        assertThat(ackAccessor.getDestination()).isEqualTo(MessagingDestinations.userAck(userId));
    }

    @Test
    void subscribeToAnotherUsersTopicOrUnknownUserDestinationIsRejected() {
        UUID userId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();

        assertThatThrownBy(() -> interceptor.preSend(
                        subscribeMessage(userId, MessagingDestinations.userMessages(otherUserId)),
                        mock(org.springframework.messaging.MessageChannel.class)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("another user");
        assertThatThrownBy(() -> interceptor.preSend(
                        subscribeMessage(userId, "/user/queue/notifications"),
                        mock(org.springframework.messaging.MessageChannel.class)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid user subscription");

        Message<?> ownTopic = interceptor.preSend(
                subscribeMessage(userId, MessagingDestinations.userMessages(userId)),
                mock(org.springframework.messaging.MessageChannel.class));
        assertThat(ownTopic).isNotNull();
    }

    private static Jwt jwt(UUID userId, String tokenValue) {
        return Jwt.withTokenValue(tokenValue)
                .header("alg", "HS256")
                .subject(userId.toString())
                .claim("username", "alice")
                .build();
    }

    private Message<byte[]> subscribeMessage(UUID userId, String destination) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setLeaveMutable(true);
        accessor.setSessionAttributes(new HashMap<>());
        accessor.setUser(new JwtHandshakeInterceptor.StompPrincipal(
                userId.toString(), "alice", "Bearer token"));
        accessor.setDestination(destination);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
