package com.socialhub.messaging.web;

import com.socialhub.messaging.MessagingDestinations;
import com.socialhub.messaging.client.CurrentBearerToken;
import com.socialhub.messaging.domain.Message;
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
 * - /app/chat.join - Join a conversation (requires membership)
 * - /app/chat.leave - Leave a conversation
 * - /app/chat.typing - Typing indicator (requires membership)
 * - /app/chat.read - Mark messages as read up to an optional messageId
 *
 * Server-to-client destinations (clients subscribe to /user/queue/** which is
 * mapped by JwtHandshakeInterceptor to /topic/user.{userId}.** on the broker):
 * - /user/queue/messages - Single delivery of new messages per participant
 * - /topic/conversation.{conversationId} - Authorized conversation topic (no new-message broadcast)
 * - /topic/conversation.{conversationId}.typing - Typing indicators
 * - /topic/conversation.{conversationId}.read - Read receipts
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
     * Broadcasts once to each participant's user queue.
     * Supports both text messages (content) and media messages (mediaId + optional caption).
     */
    @MessageMapping("/chat.sendMessage")
    public void sendMessage(@Payload SendMessageRequest request, Principal principal) {
        UUID senderId = userId(principal);
        if (request == null) {
            log.warn("Rejected empty WebSocket message request from user {}", senderId);
            return;
        }
        if (request.conversationId() == null) {
            if (request.tempId() != null) {
                messagingTemplate.convertAndSend(
                        MessagingDestinations.userAck(senderId),
                        new MessageAck(request.tempId(), null, "ERROR"));
            }
            return;
        }

        boolean isMediaMessage = request.mediaId() != null;
        boolean isAudioMessage = isMediaMessage && request.durationSeconds() != null;
        boolean isTextMessage = request.content() != null && !request.content().isBlank();

        if (!isMediaMessage && !isTextMessage) {
            if (request.tempId() != null) {
                messagingTemplate.convertAndSend(
                        MessagingDestinations.userAck(senderId),
                        new MessageAck(request.tempId(), null, "ERROR"));
            }
            return;
        }

        CurrentBearerToken.set(authorization(principal));
        try {
            Message message;
            if (isAudioMessage) {
                message = messageService.sendAudioMessage(
                        senderId, request.conversationId(), request.mediaId(), request.durationSeconds());
            } else if (isMediaMessage) {
                message = messageService.sendMediaMessage(
                        senderId, request.conversationId(), request.mediaId(), request.caption());
            } else {
                message = messageService.sendMessageForUser(
                        senderId, request.conversationId(), request.content());
            }

            // Send ACK to sender with tempId for deduplication
            if (request.tempId() != null) {
                messagingTemplate.convertAndSend(
                        MessagingDestinations.userAck(senderId),
                        new MessageAck(request.tempId(), message.getId(), "SENT"));
            }

            String type = isAudioMessage ? "AUDIO" : (isMediaMessage ? "MEDIA" : "TEXT");
            log.debug("Message sent via WebSocket: conversationId={}, messageId={}, type={}",
                    request.conversationId(), message.getId(), type);
        } catch (Exception ex) {
            log.warn("Failed to send message via WebSocket: {}", ex.getMessage());
            if (request.tempId() != null) {
                messagingTemplate.convertAndSend(
                        MessagingDestinations.userAck(senderId),
                        new MessageAck(request.tempId(), null, "ERROR"));
            }
        } finally {
            CurrentBearerToken.clear();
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
            var result = messageService.markReadForUser(
                    userId, request.conversationId(), request.messageId());
            log.debug(
                    "Marked conversation {} read through message {} for user {}",
                    request.conversationId(),
                    result.messageId(),
                    userId);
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
                        m.getMediaId(),
                        m.getDurationSeconds(),
                        m.getCreatedAt(),
                        "SENT"))
                .toList();
    }

    // ===== Request/Response Records =====

    public record SendMessageRequest(
            UUID conversationId,
            String content,
            String tempId,
            UUID mediaId,
            String caption,
            Integer durationSeconds) {}

    public record JoinConversationRequest(UUID conversationId) {}

    public record LeaveConversationRequest(UUID conversationId) {}

    public record TypingIndicatorRequest(UUID conversationId, boolean isTyping) {}

    public record MarkReadRequest(UUID conversationId, UUID messageId) {}

    public record WebSocketMessageResponse(
            UUID id,
            UUID conversationId,
            UUID senderId,
            String senderUsername,
            String senderDisplayName,
            String senderAvatarMediaId,
            String content,
            String type,
            UUID mediaId,
            Integer durationSeconds,
            Instant createdAt,
            String status) {}

    public record MessageAck(String tempId, UUID messageId, String status) {}

    public record TypingIndicatorResponse(
            UUID conversationId,
            UUID userId,
            String username,
            boolean isTyping) {}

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

    private static String authorization(Principal principal) {
        if (principal instanceof JwtHandshakeInterceptor.StompPrincipal stompPrincipal) {
            return stompPrincipal.authorization();
        }
        return null;
    }
}
