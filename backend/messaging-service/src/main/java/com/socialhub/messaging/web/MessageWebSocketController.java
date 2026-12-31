package com.socialhub.messaging.web;

import com.socialhub.messaging.interceptor.JwtHandshakeInterceptor;
import com.socialhub.messaging.service.MessageService;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.annotation.SubscribeMapping;
import org.springframework.stereotype.Controller;

/**
 * STOMP WebSocket controller for real-time messaging.
 *
 * Client-to-server destinations (prefixed with /app):
 * - /app/chat.sendMessage - Send a new message
 * - /app/chat.join - Join a conversation (subscribe to its topic)
 * - /app/chat.leave - Leave a conversation
 * - /app/chat.typing - Typing indicator
 * - /app/chat.read - Mark messages as read
 *
 * Server-to-client destinations (prefixed with /topic, /user):
 * - /topic/conversation.{conversationId} - New messages in conversation
 * - /topic/conversation.{conversationId}.typing - Typing indicators
 * - /user/queue/messages - Cross-conversation updates (new conversation, etc.)
 * - /user/queue/messages.ack - Message send acknowledgment
 */
@Controller
public class MessageWebSocketController {

    private static final Logger log = LoggerFactory.getLogger(MessageWebSocketController.class);

    private final MessageService messageService;
    private final SimpMessagingTemplate messagingTemplate;

    public MessageWebSocketController(MessageService messageService, SimpMessagingTemplate messagingTemplate) {
        this.messageService = messageService;
        this.messagingTemplate = messagingTemplate;
    }

    /**
     * Send a new message to a conversation.
     * Broadcasts to all participants subscribed to the conversation topic.
     */
    @MessageMapping("/chat.sendMessage")
    public void sendMessage(@Payload SendMessageRequest request, Principal principal) {
        UUID senderId = userId(principal);
        if (request == null) {
            log.warn("Rejected empty WebSocket message request from user {}", senderId);
            return;
        }
        if (request.conversationId() == null || request.content() == null || request.content().isBlank()) {
            if (request.tempId() != null) {
                messagingTemplate.convertAndSendToUser(
                        senderId.toString(),
                        "/queue/messages.ack",
                        new MessageAck(request.tempId(), null, "ERROR"));
            }
            return;
        }

        try {
            var message = messageService.sendMessageForUser(
                    senderId, request.conversationId(), request.content());

            // Send ACK to sender with tempId for deduplication
            if (request.tempId() != null) {
                messagingTemplate.convertAndSendToUser(
                        senderId.toString(),
                        "/queue/messages.ack",
                        new MessageAck(request.tempId(), message.getId(), "SENT"));
            }

            log.debug("Message sent via WebSocket: conversationId={}, messageId={}", request.conversationId(), message.getId());
        } catch (Exception ex) {
            log.warn("Failed to send message via WebSocket: {}", ex.getMessage());
            if (request.tempId() != null) {
                messagingTemplate.convertAndSendToUser(
                        senderId.toString(),
                        "/queue/messages.ack",
                        new MessageAck(request.tempId(), null, "ERROR"));
            }
        }
    }

    /**
     * Join a conversation - client subscribes to the conversation topic.
     * This is a no-op on server side; subscription is handled by STOMP broker.
     * We return the latest messages for initial load.
     */
    @MessageMapping("/chat.join")
    public void joinConversation(@Payload JoinConversationRequest request, Principal principal) {
        UUID userId = userId(principal);
        messageService.requireParticipant(request.conversationId(), userId);
        log.debug("User {} joined conversation {}", userId, request.conversationId());
        // Subscription to /topic/conversation.{id} is handled by client
        // This endpoint exists for explicit join tracking if needed
    }

    /**
     * Leave a conversation.
     */
    @MessageMapping("/chat.leave")
    public void leaveConversation(@Payload LeaveConversationRequest request, Principal principal) {
        UUID userId = userId(principal);
        log.debug("User {} left conversation {}", userId, request.conversationId());
    }

    /**
     * Typing indicator - broadcast to other participants in the conversation.
     */
    @MessageMapping("/chat.typing")
    public void typingIndicator(@Payload TypingIndicatorRequest request, Principal principal) {
        UUID userId = userId(principal);
        messageService.requireParticipant(request.conversationId(), userId);

        var indicator = new TypingIndicatorResponse(
                request.conversationId(),
                userId,
                username(principal),
                request.isTyping());

        // Broadcast to conversation topic, but exclude sender (client handles this)
        messagingTemplate.convertAndSend(
                "/topic/conversation." + request.conversationId() + ".typing",
                indicator);
    }

    /**
     * Mark messages as read in a conversation.
     */
    @MessageMapping("/chat.read")
    public void markRead(@Payload MarkReadRequest request, Principal principal) {
        UUID userId = userId(principal);

        try {
            int count = messageService.markReadForUser(userId, request.conversationId());

            var response = new MarkReadResponse(request.conversationId(), userId, count);
            messagingTemplate.convertAndSend(
                    "/topic/conversation." + request.conversationId() + ".read",
                    response);

            log.debug("Marked {} messages as read in conversation {} by user {}", count, request.conversationId(), userId);
        } catch (Exception ex) {
            log.warn("Failed to mark messages as read: {}", ex.getMessage());
        }
    }

    /**
     * Subscribe to a conversation's messages (for initial load via STOMP).
     * Returns recent messages for the conversation.
     */
    @SubscribeMapping("/chat.messages/{conversationId}")
    public List<WebSocketMessageResponse> getConversationMessages(
            @DestinationVariable UUID conversationId, Principal principal) {
        var messages = messageService.getMessagesForUser(
                userId(principal),
                conversationId,
                org.springframework.data.domain.PageRequest.of(0, 50));

        return messages.stream()
                .map(m -> new WebSocketMessageResponse(
                        m.getId(),
                        m.getConversationId(),
                        m.getSenderId(),
                        null, // username - would need profile lookup
                        null, // displayName
                        null, // avatarMediaId
                        m.getContent(),
                        m.getMessageType().name(),
                        m.getCreatedAt(),
                        "SENT"))
                .toList();
    }

    // ===== Request/Response Records =====

    public record SendMessageRequest(UUID conversationId, String content, String tempId) {}

    public record JoinConversationRequest(UUID conversationId) {}

    public record LeaveConversationRequest(UUID conversationId) {}

    public record TypingIndicatorRequest(UUID conversationId, boolean isTyping) {}

    public record MarkReadRequest(UUID conversationId) {}

    public record WebSocketMessageResponse(
            UUID id,
            UUID conversationId,
            UUID senderId,
            String senderUsername,
            String senderDisplayName,
            String senderAvatarMediaId,
            String content,
            String type,
            Instant createdAt,
            String status) {}

    public record MessageAck(String tempId, UUID messageId, String status) {}

    public record TypingIndicatorResponse(
            UUID conversationId,
            UUID userId,
            String username,
            boolean isTyping) {}

    public record MarkReadResponse(UUID conversationId, UUID userId, int count) {}

    private static UUID userId(Principal principal) {
        if (principal == null) {
            throw new IllegalArgumentException("Authentication required");
        }
        return UUID.fromString(principal.getName());
    }

    private static String username(Principal principal) {
        if (principal instanceof JwtHandshakeInterceptor.StompPrincipal stompPrincipal
                && stompPrincipal.username() != null) {
            return stompPrincipal.username();
        }
        return principal.getName();
    }
}
