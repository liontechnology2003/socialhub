package com.socialhub.messaging.service;

import com.socialhub.messaging.client.MessagingPolicyClient;
import com.socialhub.messaging.client.RelationshipClient;
import com.socialhub.messaging.client.RelationshipClient.RelationshipContext;
import com.socialhub.messaging.domain.Conversation;
import com.socialhub.messaging.domain.ConversationParticipant;
import com.socialhub.messaging.domain.ConversationType;
import com.socialhub.messaging.domain.Message;
import com.socialhub.messaging.repository.ConversationParticipantRepository;
import com.socialhub.messaging.repository.ConversationRepository;
import com.socialhub.messaging.repository.MessageRepository;
import com.socialhub.messaging.web.dto.ConversationSummary;
import com.socialhub.messaging.web.dto.LastMessagePreview;
import com.socialhub.platform.common.security.CurrentUser;
import com.socialhub.platform.common.web.ApiException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Business logic for creating and querying conversations. */
@Service
public class ConversationService {

    private static final String PERMISSION_EVERYONE = "EVERYONE";
    private static final String PERMISSION_FOLLOWERS = "FOLLOWERS";
    private static final int CREATE_RETRIES = 5;

    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final MessageRepository messageRepository;
    private final RelationshipClient relationshipClient;
    private final MessagingPolicyClient messagingPolicyClient;
    private final DirectConversationCreator directConversationCreator;

    public ConversationService(
            ConversationRepository conversationRepository,
            ConversationParticipantRepository participantRepository,
            MessageRepository messageRepository,
            RelationshipClient relationshipClient,
            MessagingPolicyClient messagingPolicyClient,
            DirectConversationCreator directConversationCreator) {
        this.conversationRepository = conversationRepository;
        this.participantRepository = participantRepository;
        this.messageRepository = messageRepository;
        this.relationshipClient = relationshipClient;
        this.messagingPolicyClient = messagingPolicyClient;
        this.directConversationCreator = directConversationCreator;
    }

    public Conversation createDirectConversation(UUID otherUserId) {
        return createDirectConversationForUser(CurrentUser.requireId(), otherUserId);
    }

    public Conversation createDirectConversationForUser(UUID userId, UUID otherUserId) {
        if (otherUserId == null) {
            throw MessagingErrors.validation("Invalid conversation request.", "otherUserId: must not be null");
        }
        if (otherUserId.equals(userId)) {
            throw MessagingErrors.validation(
                    "Invalid conversation request.", "otherUserId: cannot create a conversation with yourself");
        }

        RelationshipContext relationship = relationshipClient.getContext(otherUserId);
        if (relationship.blocked()) {
            throw MessagingErrors.conversationForbidden();
        }

        String directKey = directKey(userId, otherUserId);
        Optional<Conversation> existing = conversationRepository.findByDirectKey(directKey);
        if (existing.isPresent()) {
            return existing.get();
        }

        String permission = messagingPolicyClient
                .findMessagePermission(otherUserId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "The requested user does not exist."));
        if (!canMessage(permission, relationship)) {
            throw MessagingErrors.conversationForbidden();
        }

        Instant now = Instant.now();
        UUID conversationId = UUID.randomUUID();
        for (int attempt = 0; attempt < CREATE_RETRIES; attempt++) {
            try {
                return directConversationCreator.create(conversationId, userId, otherUserId, directKey, now);
            } catch (DataIntegrityViolationException ex) {
                Optional<Conversation> winner = conversationRepository.findByDirectKey(directKey);
                if (winner.isPresent()) {
                    return winner.get();
                }
                if (attempt == CREATE_RETRIES - 1) {
                    throw ex;
                }
                try {
                    Thread.sleep(20L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw ex;
                }
            }
        }
        throw new IllegalStateException("Unreachable create retry state");
    }

    private static boolean canMessage(String permission, RelationshipContext relationship) {
        return switch (permission) {
            case PERMISSION_EVERYONE -> true;
            case PERMISSION_FOLLOWERS -> relationship.following() || relationship.friend();
            default -> false; // NOBODY or unknown values fail closed.
        };
    }

    static String directKey(UUID first, UUID second) {
        String a = first.toString();
        String b = second.toString();
        return a.compareTo(b) <= 0 ? a + ":" + b : b + ":" + a;
    }

    @Transactional(readOnly = true)
    public List<ConversationSummary> listSummaries() {
        UUID userId = CurrentUser.requireId();
        List<Conversation> conversations = conversationRepository.findByParticipant(userId);
        if (conversations.isEmpty()) {
            return List.of();
        }

        List<UUID> conversationIds = conversations.stream().map(Conversation::getId).toList();
        Map<UUID, List<UUID>> participantsByConversation =
                participantRepository.findByConversationIdIn(conversationIds).stream()
                        .collect(Collectors.groupingBy(
                                ConversationParticipant::getConversationId,
                                Collectors.mapping(ConversationParticipant::getUserId, Collectors.toList())));

        Map<UUID, Message> latestByConversation =
                messageRepository.findLatestForConversations(conversationIds).stream()
                        .collect(Collectors.toMap(Message::getConversationId, Function.identity()));

        Map<UUID, Long> unreadByConversation = new HashMap<>();
        for (Object[] row : messageRepository.countUnreadByConversation(conversationIds, userId)) {
            unreadByConversation.put((UUID) row[0], ((Number) row[1]).longValue());
        }

        return conversations.stream()
                .map(conversation -> {
                    List<UUID> participantIds =
                            participantsByConversation.getOrDefault(conversation.getId(), List.of());
                    Message latest = latestByConversation.get(conversation.getId());
                    LastMessagePreview preview = latest != null ? LastMessagePreview.from(latest) : null;
                    int unread =
                            (int) Math.min(Integer.MAX_VALUE, unreadByConversation.getOrDefault(conversation.getId(), 0L));
                    return ConversationSummary.from(conversation, participantIds, preview, unread);
                })
                .toList();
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
        return participantRepository
                .findByConversationAndUser(conversationId, userId)
                .map(p -> {
                    if (p.getLastReadAt() == null) {
                        return (int) messageRepository.countByConversationIdAndSenderIdNot(conversationId, userId);
                    }
                    return (int) messageRepository.countByConversationIdAndSenderIdNotAndCreatedAtAfter(
                            conversationId, userId, p.getLastReadAt());
                })
                .orElse(0);
    }

    @Transactional(readOnly = true)
    public Conversation getConversation(UUID conversationId) {
        UUID userId = CurrentUser.requireId();
        Conversation conversation =
                conversationRepository.findById(conversationId).orElseThrow(MessagingErrors::conversationNotFound);
        if (!participantRepository.existsByConversationIdAndUserId(conversationId, userId)) {
            // Hide conversation existence from non-participants (D2).
            throw MessagingErrors.conversationNotFound();
        }
        return conversation;
    }
}
