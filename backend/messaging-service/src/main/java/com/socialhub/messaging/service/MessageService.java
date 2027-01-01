package com.socialhub.messaging.service;

import com.socialhub.messaging.domain.Conversation;
import com.socialhub.messaging.domain.ConversationParticipant;
import com.socialhub.messaging.domain.Message;
import com.socialhub.messaging.domain.MessageType;
import com.socialhub.messaging.repository.ConversationParticipantRepository;
import com.socialhub.messaging.repository.ConversationRepository;
import com.socialhub.messaging.repository.MessageRepository;
import com.socialhub.platform.common.outbox.OutboxService;
import com.socialhub.platform.common.security.CurrentUser;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Business logic for sending and reading messages. */
@Service
public class MessageService {

    private static final Logger log = LoggerFactory.getLogger(MessageService.class);

    private final MessageRepository messageRepository;
    private final ConversationParticipantRepository participantRepository;
    private final ConversationRepository conversationRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final OutboxService outboxService;

    public MessageService(
            MessageRepository messageRepository,
            ConversationParticipantRepository participantRepository,
            ConversationRepository conversationRepository,
            SimpMessagingTemplate messagingTemplate,
            OutboxService outboxService) {
        this.messageRepository = messageRepository;
        this.participantRepository = participantRepository;
        this.conversationRepository = conversationRepository;
        this.messagingTemplate = messagingTemplate;
        this.outboxService = outboxService;
    }

    @Transactional
    public Message sendMessage(UUID conversationId, String content) {
        return sendMessageForUser(CurrentUser.requireId(), conversationId, content);
    }

    @Transactional
    public Message sendMessageForUser(UUID senderId, UUID conversationId, String content) {
        Instant now = Instant.now();

        var participant =
                participantRepository
                        .findByConversationAndUser(conversationId, senderId)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "You are not a participant of conversation: " + conversationId));

        Message message =
                new Message(
                        UUID.randomUUID(),
                        conversationId,
                        senderId,
                        content,
                        MessageType.TEXT,
                        now,
                        null);
        message = messageRepository.save(message);

        // Mark the conversation as read for the sender
        participant.markRead();
        participantRepository.save(participant);

        // Update conversation's updatedAt for inbox ordering
        Conversation conversation = conversationRepository.findById(conversationId).orElseThrow();
        conversation.touch();
        conversationRepository.save(conversation);

        // Record MessageSent for each other participant in the same transaction so
        // notification-service can notify recipients asynchronously (SRS §11.1).
        // Private message bodies are intentionally omitted from the event payload.
        for (ConversationParticipant recipient :
                participantRepository.findByConversationId(conversationId)) {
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

        // Broadcast to WebSocket subscribers (both REST and WebSocket paths)
        broadcastMessage(message, senderId);

        return message;
    }

    private void broadcastMessage(Message message, UUID senderId) {
        try {
            var response = new WebSocketMessageBroadcast(
                    message.getId(),
                    message.getConversationId(),
                    senderId,
                    message.getContent(),
                    message.getMessageType().name(),
                    message.getCreatedAt(),
                    "SENT");

            for (ConversationParticipant participant :
                    participantRepository.findByConversationId(message.getConversationId())) {
                messagingTemplate.convertAndSendToUser(
                        participant.getUserId().toString(), "/queue/messages", response);
            }
            messagingTemplate.convertAndSend(
                    "/topic/conversation." + message.getConversationId(), response);
        } catch (Exception ex) {
            log.warn("Failed to broadcast message {} via WebSocket", message.getId(), ex);
        }
    }

    // Internal record for WebSocket broadcast
    private record WebSocketMessageBroadcast(
            UUID id,
            UUID conversationId,
            UUID senderId,
            String content,
            String type,
            Instant createdAt,
            String status) {}

    @Transactional(readOnly = true)
    public Page<Message> getMessages(UUID conversationId, Pageable pageable) {
        return getMessagesForUser(CurrentUser.requireId(), conversationId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Message> getMessagesForUser(UUID userId, UUID conversationId, Pageable pageable) {
        if (!participantRepository.existsByConversationIdAndUserId(conversationId, userId)) {
            throw new IllegalArgumentException("You are not a participant of conversation: " + conversationId);
        }
        return messageRepository.findByConversationIdOrderByCreatedAtDesc(conversationId, pageable);
    }

    @Transactional(readOnly = true)
    public void requireParticipant(UUID conversationId, UUID userId) {
        if (!participantRepository.existsByConversationIdAndUserId(conversationId, userId)) {
            throw new IllegalArgumentException("You are not a participant of conversation: " + conversationId);
        }
    }

    @Transactional(readOnly = true)
    public List<Message> getMessagesAfter(UUID conversationId, Instant after) {
        UUID userId = CurrentUser.requireId();
        if (!participantRepository.existsByConversationIdAndUserId(conversationId, userId)) {
            throw new IllegalArgumentException("You are not a participant of conversation: " + conversationId);
        }
        return messageRepository.findByConversationIdAndCreatedAtAfter(conversationId, after);
    }

    @Transactional
    public int markRead(UUID conversationId) {
        return markReadForUser(CurrentUser.requireId(), conversationId);
    }

    @Transactional
    public int markReadForUser(UUID userId, UUID conversationId) {
        var participant =
                participantRepository
                        .findByConversationAndUser(conversationId, userId)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "You are not a participant of conversation: " + conversationId));
        participant.markRead();
        participantRepository.save(participant);
        return 1;
    }
}
