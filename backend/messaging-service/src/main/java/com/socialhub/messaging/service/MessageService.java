package com.socialhub.messaging.service;

import com.socialhub.messaging.domain.Conversation;
import com.socialhub.messaging.domain.ConversationParticipant;
import com.socialhub.messaging.domain.Message;
import com.socialhub.messaging.domain.MessageType;
import com.socialhub.messaging.repository.ConversationParticipantRepository;
import com.socialhub.messaging.repository.ConversationRepository;
import com.socialhub.messaging.repository.MessageRepository;
import com.socialhub.platform.common.security.CurrentUser;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Business logic for sending and reading messages. */
@Service
public class MessageService {

    private final MessageRepository messageRepository;
    private final ConversationParticipantRepository participantRepository;
    private final ConversationRepository conversationRepository;

    public MessageService(
            MessageRepository messageRepository,
            ConversationParticipantRepository participantRepository,
            ConversationRepository conversationRepository) {
        this.messageRepository = messageRepository;
        this.participantRepository = participantRepository;
        this.conversationRepository = conversationRepository;
    }

    @Transactional
    public Message sendMessage(UUID conversationId, String content) {
        UUID senderId = CurrentUser.requireId();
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

        return message;
    }

    @Transactional(readOnly = true)
    public Page<Message> getMessages(UUID conversationId, Pageable pageable) {
        UUID userId = CurrentUser.requireId();
        if (!participantRepository.existsByConversationIdAndUserId(conversationId, userId)) {
            throw new IllegalArgumentException("You are not a participant of conversation: " + conversationId);
        }
        return messageRepository.findByConversationIdOrderByCreatedAtDesc(conversationId, pageable);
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
        UUID userId = CurrentUser.requireId();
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
