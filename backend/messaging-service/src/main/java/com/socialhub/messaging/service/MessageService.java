package com.socialhub.messaging.service;

import com.socialhub.messaging.MessagingDestinations;
import com.socialhub.messaging.client.MediaClient;
import com.socialhub.messaging.client.RelationshipClient;
import com.socialhub.messaging.domain.Conversation;
import com.socialhub.messaging.domain.ConversationParticipant;
import com.socialhub.messaging.domain.Message;
import com.socialhub.messaging.domain.MessageType;
import com.socialhub.messaging.repository.ConversationParticipantRepository;
import com.socialhub.messaging.repository.ConversationRepository;
import com.socialhub.messaging.repository.MessageRepository;
import com.socialhub.messaging.web.dto.ReadReceiptResponse;
import com.socialhub.platform.common.outbox.OutboxService;
import com.socialhub.platform.common.security.CurrentUser;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Business logic for sending and reading messages. */
@Service
public class MessageService {

    private static final Logger log = LoggerFactory.getLogger(MessageService.class);
    private static final int MAX_CURSOR_LIMIT = 100;

    private final MessageRepository messageRepository;
    private final ConversationParticipantRepository participantRepository;
    private final ConversationRepository conversationRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final OutboxService outboxService;
    private final RelationshipClient relationshipClient;
    private final MediaClient mediaClient;
    private final int maxMessageLength;

    public MessageService(
            MessageRepository messageRepository,
            ConversationParticipantRepository participantRepository,
            ConversationRepository conversationRepository,
            SimpMessagingTemplate messagingTemplate,
            OutboxService outboxService,
            RelationshipClient relationshipClient,
            MediaClient mediaClient,
            @Value("${socialhub.messaging.max-message-length:2000}") int maxMessageLength) {
        this.messageRepository = messageRepository;
        this.participantRepository = participantRepository;
        this.conversationRepository = conversationRepository;
        this.messagingTemplate = messagingTemplate;
        this.outboxService = outboxService;
        this.relationshipClient = relationshipClient;
        this.mediaClient = mediaClient;
        this.maxMessageLength = maxMessageLength;
    }

    @Transactional
    public Message sendMessage(UUID conversationId, String content) {
        return sendMessageForUser(CurrentUser.requireId(), conversationId, content);
    }

    @Transactional
    public Message sendMessageForUser(UUID senderId, UUID conversationId, String content) {
        String normalized = normalizeContent(content);
        Instant now = Instant.now();

        Conversation conversation = requireConversation(conversationId);
        ConversationParticipant participant = participantRepository
                .findByConversationAndUser(conversationId, senderId)
                .orElseThrow(MessagingErrors::conversationNotFound);
        List<ConversationParticipant> participants = participantRepository.findByConversationId(conversationId);
        enforceNotBlocked(senderId, participants);

        Message message = new Message(
                UUID.randomUUID(),
                conversationId,
                senderId,
                normalized,
                MessageType.TEXT,
                now,
                null);
        message = messageRepository.save(message);

        // Mark the conversation as read up to the sender's own message.
        participant.advanceRead(now, message.getId());
        participantRepository.save(participant);

        // Update conversation's updatedAt for inbox ordering.
        conversation.touch();
        conversationRepository.save(conversation);

        // Record MessageSent for each other participant in the same transaction so
        // notification-service can notify recipients asynchronously (SRS 11.1).
        // Private message bodies are intentionally omitted from the event payload.
        for (ConversationParticipant recipient : participants) {
            if (recipient.getUserId().equals(senderId)) {
                continue;
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageId", message.getId());
            payload.put("conversationId", conversationId);
            payload.put("senderId", senderId);
            payload.put("recipientId", recipient.getUserId());
            payload.put("createdAt", message.getCreatedAt());
            outboxService.enqueue("MessageSent", message.getId(), payload);
        }

        // Deliver once per participant via their user queue; clients filter by conversation.
        broadcastMessage(message, senderId, participants);

        return message;
    }

    @Transactional
    public Message sendMediaMessage(UUID senderId, UUID conversationId, UUID mediaId, String caption) {
        Instant now = Instant.now();

        Conversation conversation = requireConversation(conversationId);
        ConversationParticipant participant = participantRepository
                .findByConversationAndUser(conversationId, senderId)
                .orElseThrow(MessagingErrors::conversationNotFound);
        List<ConversationParticipant> participants = participantRepository.findByConversationId(conversationId);
        enforceNotBlocked(senderId, participants);

        // Validate media ownership and readiness
        if (!mediaClient.validateMedia(mediaId, senderId)) {
            throw MessagingErrors.validation("Invalid media.", "mediaId: media not found, not ready, or not owned by sender");
        }

        String content = caption != null ? caption.trim() : "";
        if (content.length() > maxMessageLength) {
            throw MessagingErrors.validation(
                    "Invalid caption.",
                    "caption: must be at most " + maxMessageLength + " characters");
        }

        Message message = new Message(
                UUID.randomUUID(),
                conversationId,
                senderId,
                content.isEmpty() ? null : content,
                MessageType.MEDIA,
                now,
                null);
        message.setMediaId(mediaId);
        message = messageRepository.save(message);

        // Mark the conversation as read up to the sender's own message.
        participant.advanceRead(now, message.getId());
        participantRepository.save(participant);

        // Update conversation's updatedAt for inbox ordering.
        conversation.touch();
        conversationRepository.save(conversation);

        // Record MessageSent for each other participant
        for (ConversationParticipant recipient : participants) {
            if (recipient.getUserId().equals(senderId)) {
                continue;
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageId", message.getId());
            payload.put("conversationId", conversationId);
            payload.put("senderId", senderId);
            payload.put("recipientId", recipient.getUserId());
            payload.put("createdAt", message.getCreatedAt());
            payload.put("mediaId", mediaId);
            outboxService.enqueue("MessageSent", message.getId(), payload);
        }

        // Deliver once per participant via their user queue
        broadcastMessage(message, senderId, participants);

        return message;
    }

    @Transactional
    public Message sendAudioMessage(UUID senderId, UUID conversationId, UUID mediaId, Integer durationSeconds) {
        Instant now = Instant.now();

        Conversation conversation = requireConversation(conversationId);
        ConversationParticipant participant = participantRepository
                .findByConversationAndUser(conversationId, senderId)
                .orElseThrow(MessagingErrors::conversationNotFound);
        List<ConversationParticipant> participants = participantRepository.findByConversationId(conversationId);
        enforceNotBlocked(senderId, participants);

        // Validate media ownership and readiness (must be audio)
        if (!mediaClient.validateMedia(mediaId, senderId)) {
            throw MessagingErrors.validation("Invalid audio.", "mediaId: audio not found, not ready, or not owned by sender");
        }
        if (durationSeconds != null && durationSeconds < 0) {
            throw MessagingErrors.validation("Invalid audio.", "durationSeconds: must be non-negative");
        }

        Message message = new Message(
                UUID.randomUUID(),
                conversationId,
                senderId,
                null, // No text content for audio messages
                MessageType.AUDIO,
                now,
                null);
        message.setMediaId(mediaId);
        message.setDurationSeconds(durationSeconds);
        message = messageRepository.save(message);

        // Mark the conversation as read up to the sender's own message.
        participant.advanceRead(now, message.getId());
        participantRepository.save(participant);

        // Update conversation's updatedAt for inbox ordering.
        conversation.touch();
        conversationRepository.save(conversation);

        // Record MessageSent for each other participant
        for (ConversationParticipant recipient : participants) {
            if (recipient.getUserId().equals(senderId)) {
                continue;
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageId", message.getId());
            payload.put("conversationId", conversationId);
            payload.put("senderId", senderId);
            payload.put("recipientId", recipient.getUserId());
            payload.put("createdAt", message.getCreatedAt());
            payload.put("mediaId", mediaId);
            payload.put("durationSeconds", durationSeconds);
            outboxService.enqueue("MessageSent", message.getId(), payload);
        }

        // Deliver once per participant via their user queue
        broadcastMessage(message, senderId, participants);

        return message;
    }

    private String normalizeContent(String content) {
        if (content == null || content.isBlank()) {
            throw MessagingErrors.validation("Invalid message.", "content: must not be blank");
        }
        String trimmed = content.trim();
        if (trimmed.length() > maxMessageLength) {
            throw MessagingErrors.validation(
                    "Invalid message.",
                    "content: must be at most " + maxMessageLength + " characters");
        }
        return trimmed;
    }

    private void enforceNotBlocked(UUID senderId, List<ConversationParticipant> participants) {
        for (ConversationParticipant other : participants) {
            if (other.getUserId().equals(senderId)) {
                continue;
            }
            if (relationshipClient.getContext(other.getUserId()).blocked()) {
                throw MessagingErrors.conversationForbidden();
            }
        }
    }

    private Conversation requireConversation(UUID conversationId) {
        return conversationRepository
                .findById(conversationId)
                .orElseThrow(MessagingErrors::conversationNotFound);
    }

    private void requireMembership(UUID conversationId, UUID userId) {
        if (!participantRepository.existsByConversationIdAndUserId(conversationId, userId)) {
            // Hide conversation existence from non-participants (D2).
            throw MessagingErrors.conversationNotFound();
        }
    }

    private void broadcastMessage(
            Message message, UUID senderId, List<ConversationParticipant> participants) {
        try {
            var response = new WebSocketMessageBroadcast(
                    message.getId(),
                    message.getConversationId(),
                    senderId,
                    message.getContent(),
                    message.getMessageType().name(),
                    message.getMediaId(),
                    message.getDurationSeconds(),
                    message.getCreatedAt(),
                    "SENT");

            for (ConversationParticipant participant : participants) {
                messagingTemplate.convertAndSend(
                        MessagingDestinations.userMessages(participant.getUserId()), response);
            }
        } catch (Exception ex) {
            log.warn("Failed to broadcast message {} via WebSocket", message.getId(), ex);
        }
    }

    private void broadcastReadReceipt(UUID conversationId, UUID userId, UUID messageId, Instant readAt) {
        try {
            messagingTemplate.convertAndSend(
                    "/topic/conversation." + conversationId + ".read",
                    new ReadReceiptResponse(conversationId, userId, messageId, readAt));
        } catch (Exception ex) {
            log.warn("Failed to broadcast read receipt for conversation {}", conversationId, ex);
        }
    }

    // Internal record for WebSocket broadcast
    private record WebSocketMessageBroadcast(
            UUID id,
            UUID conversationId,
            UUID senderId,
            String content,
            String type,
            UUID mediaId,
            Integer durationSeconds,
            Instant createdAt,
            String status) {}

    public record MarkReadResult(int count, UUID messageId, Instant readAt) {}

    public record CursorPage(List<Message> messages, String nextCursor) {}

    @Transactional(readOnly = true)
    public Page<Message> getMessages(UUID conversationId, Pageable pageable) {
        return getMessagesForUser(CurrentUser.requireId(), conversationId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Message> getMessagesForUser(UUID userId, UUID conversationId, Pageable pageable) {
        requireConversation(conversationId);
        requireMembership(conversationId, userId);
        return messageRepository.findByConversationIdOrderByCreatedAtDesc(conversationId, pageable);
    }

    @Transactional(readOnly = true)
    public CursorPage getMessageCursorPage(UUID userId, UUID conversationId, String cursor, int limit) {
        requireConversation(conversationId);
        requireMembership(conversationId, userId);
        if (limit < 1 || limit > MAX_CURSOR_LIMIT) {
            throw MessagingErrors.validation("Invalid page request.", "limit: must be between 1 and " + MAX_CURSOR_LIMIT);
        }

        List<Message> fetched;
        if (cursor == null || cursor.isBlank()) {
            fetched = messageRepository.findByConversationIdOrderByCreatedAtDescIdDesc(
                    conversationId, PageRequest.of(0, limit + 1));
        } else {
            Cursor parsed = parseCursor(cursor);
            fetched = new ArrayList<>(messageRepository.findPageBefore(
                    conversationId, parsed.createdAt(), parsed.messageId(), limit + 1));
        }

        boolean hasMore = fetched.size() > limit;
        List<Message> page = hasMore ? fetched.subList(0, limit) : fetched;
        String nextCursor = null;
        if (hasMore && !page.isEmpty()) {
            Message oldest = page.get(page.size() - 1);
            nextCursor = oldest.getCreatedAt() + "|" + oldest.getId();
        }
        return new CursorPage(List.copyOf(page), nextCursor);
    }

    private static Cursor parseCursor(String cursor) {
        int separator = cursor.lastIndexOf('|');
        if (separator <= 0 || separator == cursor.length() - 1) {
            throw invalidCursor();
        }
        try {
            Instant createdAt = Instant.parse(cursor.substring(0, separator));
            UUID messageId = UUID.fromString(cursor.substring(separator + 1));
            return new Cursor(createdAt, messageId);
        } catch (Exception ex) {
            throw invalidCursor();
        }
    }

    private static com.socialhub.platform.common.web.ApiException invalidCursor() {
        return MessagingErrors.validation("Invalid message cursor.", "before: cursor is not valid");
    }

    private record Cursor(Instant createdAt, UUID messageId) {}

    @Transactional(readOnly = true)
    public void requireParticipant(UUID conversationId, UUID userId) {
        requireConversation(conversationId);
        requireMembership(conversationId, userId);
    }

    @Transactional(readOnly = true)
    public List<Message> getMessagesAfter(UUID conversationId, Instant after) {
        UUID userId = CurrentUser.requireId();
        requireConversation(conversationId);
        requireMembership(conversationId, userId);
        return messageRepository.findByConversationIdAndCreatedAtAfter(conversationId, after);
    }

    @Transactional
    public MarkReadResult markRead(UUID conversationId, UUID messageId) {
        return markReadForUser(CurrentUser.requireId(), conversationId, messageId);
    }

    @Transactional
    public MarkReadResult markReadForUser(UUID userId, UUID conversationId, UUID messageId) {
        requireConversation(conversationId);
        ConversationParticipant participant = participantRepository
                .findByConversationAndUser(conversationId, userId)
                .orElseThrow(MessagingErrors::conversationNotFound);

        Message watermark;
        if (messageId != null) {
            watermark = messageRepository
                    .findById(messageId)
                    .filter(message -> message.getConversationId().equals(conversationId))
                    .orElseThrow(MessagingErrors::messageNotFound);
        } else {
            watermark = messageRepository.findFirstByConversationIdOrderByCreatedAtDescIdDesc(conversationId).orElse(null);
        }

        if (watermark == null) {
            if (participant.getLastReadAt() == null) {
                Instant now = Instant.now();
                participant.advanceRead(now, null);
                participantRepository.save(participant);
                broadcastReadReceipt(conversationId, userId, null, now);
                return new MarkReadResult(1, null, now);
            }
            return new MarkReadResult(0, participant.getLastReadMessageId(), participant.getLastReadAt());
        }

        Instant readAt = watermark.getCreatedAt();
        UUID resolvedMessageId = watermark.getId();
        boolean alreadyAtOrPast = participant.getLastReadAt() != null
                && (readAt.isBefore(participant.getLastReadAt())
                        || (readAt.equals(participant.getLastReadAt())
                                && resolvedMessageId.equals(participant.getLastReadMessageId())));
        if (!alreadyAtOrPast) {
            participant.advanceRead(readAt, resolvedMessageId);
            participantRepository.save(participant);
            broadcastReadReceipt(conversationId, userId, resolvedMessageId, readAt);
            return new MarkReadResult(1, resolvedMessageId, readAt);
        }
        return new MarkReadResult(0, participant.getLastReadMessageId(), participant.getLastReadAt());
    }
}
