package com.socialhub.messaging.service;

import com.socialhub.messaging.domain.Conversation;
import com.socialhub.messaging.domain.ConversationType;
import com.socialhub.messaging.domain.ConversationParticipant;
import com.socialhub.messaging.domain.Message;
import com.socialhub.messaging.repository.ConversationParticipantRepository;
import com.socialhub.messaging.repository.ConversationRepository;
import com.socialhub.messaging.repository.MessageRepository;
import com.socialhub.platform.common.security.CurrentUser;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Business logic for creating and querying conversations. */
@Service
public class ConversationService {

    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final MessageRepository messageRepository;

    public ConversationService(
            ConversationRepository conversationRepository,
            ConversationParticipantRepository participantRepository,
            MessageRepository messageRepository) {
        this.conversationRepository = conversationRepository;
        this.participantRepository = participantRepository;
        this.messageRepository = messageRepository;
    }

    @Transactional
    public Conversation createDirectConversation(UUID otherUserId) {
        UUID userId = CurrentUser.requireId();
        if (otherUserId.equals(userId)) {
            throw new IllegalArgumentException("Cannot create a conversation with yourself");
        }

        // Check if a direct conversation already exists between these two users
        var existing =
                conversationRepository.findByParticipant(userId).stream()
                        .filter(c -> c.getType() == ConversationType.DIRECT)
                        .filter(
                                c ->
                                        participantRepository
                                                .findByConversationId(c.getId())
                                                .stream()
                                                .anyMatch(p -> p.getUserId().equals(otherUserId)))
                        .findFirst();
        if (existing.isPresent()) {
            return existing.get();
        }

        Instant now = Instant.now();
        Conversation conversation =
                new Conversation(UUID.randomUUID(), ConversationType.DIRECT, null, now, now);
        conversation = conversationRepository.save(conversation);

        participantRepository.save(new ConversationParticipant(conversation.getId(), userId, now, null));
        participantRepository.save(new ConversationParticipant(conversation.getId(), otherUserId, now, null));
        return conversation;
    }

    @Transactional(readOnly = true)
    public List<Conversation> listConversations() {
        UUID userId = CurrentUser.requireId();
        return conversationRepository.findByParticipant(userId);
    }

    @Transactional(readOnly = true)
    public List<UUID> getParticipantIds(UUID conversationId) {
        return participantRepository.findByConversationId(conversationId).stream()
                .map(ConversationParticipant::getUserId)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<Message> getLastMessage(UUID conversationId) {
        return messageRepository.findFirstByConversationIdOrderByCreatedAtDescIdDesc(conversationId);
    }

    @Transactional(readOnly = true)
    public int getUnreadCount(UUID conversationId, UUID userId) {
        return participantRepository.findByConversationAndUser(conversationId, userId)
                .map(p -> {
                    if (p.getLastReadAt() == null) {
                        return (int) messageRepository.countByConversationIdAndSenderIdNot(conversationId, userId);
                    }
                    return (int) messageRepository.countByConversationIdAndSenderIdNotAndCreatedAtAfter(conversationId, userId, p.getLastReadAt());
                })
                .orElse(0);
    }

    @Transactional(readOnly = true)
    public Conversation getConversation(UUID conversationId) {
        UUID userId = CurrentUser.requireId();
        return conversationRepository
                .findByIdWithParticipant(conversationId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Conversation not found: " + conversationId));
    }
}
