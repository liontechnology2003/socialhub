package com.socialhub.messaging.repository;

import com.socialhub.messaging.domain.ConversationParticipant;
import com.socialhub.messaging.domain.ConversationParticipantId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Data access for {@link ConversationParticipant} entities. */
@Repository
public interface ConversationParticipantRepository
        extends JpaRepository<ConversationParticipant, ConversationParticipantId> {

    List<ConversationParticipant> findByConversationId(UUID conversationId);

    List<ConversationParticipant> findByConversationIdIn(java.util.Collection<UUID> conversationIds);

    List<ConversationParticipant> findByUserId(UUID userId);

    @Query(
            value = """
                SELECT p FROM ConversationParticipant p
                WHERE p.conversationId = :conversationId AND p.userId = :userId
                """)
    Optional<ConversationParticipant> findByConversationAndUser(
            @Param("conversationId") UUID conversationId, @Param("userId") UUID userId);

    boolean existsByConversationIdAndUserId(UUID conversationId, UUID userId);

    @Query(
            value = """
                SELECT p FROM ConversationParticipant p
                WHERE p.conversationId = :conversationId AND p.userId != :userId
                  AND (p.lastReadAt IS NULL OR p.lastReadAt < :after)
                """)
    long countUnreadMessages(
            @Param("conversationId") UUID conversationId,
            @Param("userId") UUID userId,
            @Param("after") Instant after);

    @Query(
            value = """
                SELECT COUNT(m) FROM Message m
                WHERE m.conversationId = :conversationId
                  AND m.senderId != :userId
                  AND (m.createdAt > :lastReadAt OR :lastReadAt IS NULL)
                """)
    long countUnreadMessagesSince(
            @Param("conversationId") UUID conversationId,
            @Param("userId") UUID userId,
            @Param("lastReadAt") Instant lastReadAt);
}
