package com.socialhub.messaging.service;

import com.socialhub.messaging.domain.Conversation;
import com.socialhub.messaging.domain.ConversationParticipant;
import com.socialhub.messaging.domain.ConversationType;
import com.socialhub.messaging.repository.ConversationParticipantRepository;
import com.socialhub.messaging.repository.ConversationRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inserts a direct conversation and its two participants in an isolated
 * transaction so a unique-key race can be rolled back and resolved by the caller.
 */
@Component
public class DirectConversationCreator {

    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;

    public DirectConversationCreator(
            ConversationRepository conversationRepository,
            ConversationParticipantRepository participantRepository) {
        this.conversationRepository = conversationRepository;
        this.participantRepository = participantRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Conversation create(
            UUID conversationId, UUID userId, UUID otherUserId, String directKey, Instant now) {
        Conversation conversation =
                new Conversation(conversationId, ConversationType.DIRECT, null, now, now, directKey);
        conversationRepository.saveAndFlush(conversation);
        participantRepository.save(new ConversationParticipant(conversationId, userId, now, null));
        participantRepository.save(new ConversationParticipant(conversationId, otherUserId, now, null));
        participantRepository.flush();
        return conversation;
    }
}
