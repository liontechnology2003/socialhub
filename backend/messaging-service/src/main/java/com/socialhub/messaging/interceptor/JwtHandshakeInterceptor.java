package com.socialhub.messaging.interceptor;

import com.socialhub.messaging.MessagingDestinations;
import com.socialhub.messaging.repository.ConversationParticipantRepository;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.lang.Nullable;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

/** Authenticates STOMP connections and protects conversation topic subscriptions. */
@Component
public class JwtHandshakeInterceptor implements HandshakeInterceptor, ChannelInterceptor {

    private static final Logger log = LoggerFactory.getLogger(JwtHandshakeInterceptor.class);
    private static final Pattern CONVERSATION_DESTINATION =
            Pattern.compile("^/topic/conversation\\.([0-9a-fA-F-]+)(?:\\.(?:typing|read))?$");
    private static final Pattern USER_TOPIC_DESTINATION =
            Pattern.compile("^/topic/user\\.([0-9a-fA-F-]+)\\.messages(?:\\.ack)?$");

    private final JwtDecoder jwtDecoder;
    private final ConversationParticipantRepository participants;

    public JwtHandshakeInterceptor(
            JwtDecoder jwtDecoder, ConversationParticipantRepository participants) {
        this.jwtDecoder = jwtDecoder;
        this.participants = participants;
    }

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Map<String, Object> attributes) {
        String token = extractToken(request);
        if (token == null) {
            return true; // SockJS sends the access token in the STOMP CONNECT frame.
        }

        try {
            Jwt jwt = jwtDecoder.decode(token);
            attributes.put("jwt", jwt);
            attributes.put("bearerToken", token);
        } catch (Exception ex) {
            log.debug("WebSocket handshake token was not accepted: {}", ex.getMessage());
        }
        return true;
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            @Nullable Exception exception) {}

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            authenticate(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            String destination = accessor.getDestination();
            String rewritten = rewriteUserSubscription(destination, accessor.getUser());
            if (rewritten != null) {
                return withDestination(message, accessor, rewritten);
            }
            authorizeUserTopicSubscription(destination, accessor.getUser());
            authorizeConversationSubscription(accessor);
        }
        return message;
    }

    /**
     * Maps the logical /user/queue destinations onto RabbitMQ-friendly per-user
     * topics. Direct subscriptions to /topic/user.{id}.* are validated but not
     * rewritten.
     */
    private String rewriteUserSubscription(String destination, Principal principal) {
        if (MessagingDestinations.USER_MESSAGES_SUBSCRIPTION.equals(destination)) {
            return MessagingDestinations.userMessages(requireUserId(principal));
        }
        if (MessagingDestinations.USER_ACK_SUBSCRIPTION.equals(destination)) {
            return MessagingDestinations.userAck(requireUserId(principal));
        }
        if (destination != null && destination.startsWith("/user/")) {
            throw new IllegalArgumentException("Invalid user subscription");
        }
        return null;
    }

    private void authorizeUserTopicSubscription(String destination, Principal principal) {
        if (destination == null || !destination.startsWith(MessagingDestinations.USER_TOPIC_PREFIX)) {
            return;
        }
        Matcher matcher = USER_TOPIC_DESTINATION.matcher(destination);
        if (!matcher.matches() || principal == null) {
            throw new IllegalArgumentException("Invalid user subscription");
        }
        UUID ownerId = UUID.fromString(matcher.group(1));
        if (!ownerId.toString().equals(principal.getName())) {
            throw new IllegalArgumentException("You cannot subscribe to another user's queue");
        }
    }

    private UUID requireUserId(Principal principal) {
        if (principal == null) {
            throw new IllegalArgumentException("Authentication required");
        }
        return UUID.fromString(principal.getName());
    }

    private Message<?> withDestination(Message<?> message, StompHeaderAccessor accessor, String destination) {
        if (accessor.isMutable()) {
            accessor.setDestination(destination);
            return message;
        }
        StompHeaderAccessor mutable = StompHeaderAccessor.wrap(message);
        mutable.setLeaveMutable(true);
        mutable.setDestination(destination);
        return MessageBuilder.createMessage(message.getPayload(), mutable.getMessageHeaders());
    }

    private void authenticate(StompHeaderAccessor accessor) {
        Jwt jwt = null;
        String token = null;
        Map<String, Object> attributes = accessor.getSessionAttributes();
        if (attributes != null && attributes.get("jwt") instanceof Jwt handshakeJwt) {
            jwt = handshakeJwt;
            if (attributes.get("bearerToken") instanceof String handshakeToken) {
                token = handshakeToken;
            }
        }

        if (jwt == null) {
            String header = accessor.getFirstNativeHeader(HttpHeaders.AUTHORIZATION);
            if (header != null && header.startsWith("Bearer ")) {
                token = header.substring(7);
            } else {
                token = header;
            }
            if (token == null || token.isBlank()) {
                throw new IllegalArgumentException("Authentication required");
            }
            jwt = jwtDecoder.decode(token);
        }

        String subject = jwt.getSubject();
        UUID.fromString(subject);
        String authorization = token == null || token.isBlank() ? null : "Bearer " + token;
        accessor.setUser(new StompPrincipal(subject, jwt.getClaimAsString("username"), authorization));
    }

    private void authorizeConversationSubscription(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        if (destination == null || !destination.startsWith("/topic/conversation.")) {
            return;
        }

        Matcher matcher = CONVERSATION_DESTINATION.matcher(destination);
        Principal principal = accessor.getUser();
        if (!matcher.matches() || principal == null) {
            throw new IllegalArgumentException("Invalid conversation subscription");
        }

        UUID conversationId = UUID.fromString(matcher.group(1));
        UUID userId = UUID.fromString(principal.getName());
        if (!participants.existsByConversationIdAndUserId(conversationId, userId)) {
            throw new IllegalArgumentException("You are not a participant of this conversation");
        }
    }

    private String extractToken(ServerHttpRequest request) {
        String authorization = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization != null && authorization.startsWith("Bearer ")) {
            return authorization.substring(7);
        }

        String query = request.getURI().getRawQuery();
        if (query == null) {
            return null;
        }
        for (String parameter : query.split("&")) {
            String[] pair = parameter.split("=", 2);
            if (pair.length == 2 && "token".equals(pair[0])) {
                return URLDecoder.decode(pair[1], StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    public record StompPrincipal(String userId, String username, String authorization) implements Principal {
        @Override
        public String getName() {
            return userId;
        }
    }
}
