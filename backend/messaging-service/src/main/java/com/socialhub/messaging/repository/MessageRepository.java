package com.socialhub.messaging.repository;

import com.socialhub.messaging.domain.Message;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Data access for {@link Message} entities. */
@Repository
public interface MessageRepository extends JpaRepository<Message, UUID> {

    Page<Message> findByConversationIdOrderByCreatedAtDesc(UUID conversationId, Pageable pageable);

    List<Message> findByConversationIdOrderByCreatedAtDescIdDesc(UUID conversationId, Pageable pageable);

    List<Message> findByConversationIdAndCreatedAtAfter(UUID conversationId, java.time.Instant after);

    boolean existsByIdAndConversationId(UUID id, UUID conversationId);

    Optional<Message> findFirstByConversationIdOrderByCreatedAtDescIdDesc(UUID conversationId);

    long countByConversationIdAndSenderIdNot(UUID conversationId, UUID senderId);

    long countByConversationIdAndSenderIdNotAndCreatedAtAfter(UUID conversationId, UUID senderId, Instant after);

    @Query(
            value = """
                SELECT m.* FROM message m
                WHERE m.conversation_id = :conversationId
                  AND (m.created_at < :beforeCreatedAt
                       OR (m.created_at = :beforeCreatedAt
                           AND CAST(m.id AS VARCHAR) < CAST(:beforeId AS VARCHAR)))
                ORDER BY m.created_at DESC, m.id DESC
                LIMIT :limit
                """,
            nativeQuery = true)
    List<Message> findPageBefore(
            @Param("conversationId") UUID conversationId,
            @Param("beforeCreatedAt") Instant beforeCreatedAt,
            @Param("beforeId") UUID beforeId,
            @Param("limit") int limit);

    @Query(
            value = """
                SELECT m.* FROM message m
                WHERE m.id IN (
                    SELECT ranked.id FROM (
                        SELECT m2.id,
                               ROW_NUMBER() OVER (
                                   PARTITION BY m2.conversation_id
                                   ORDER BY m2.created_at DESC, m2.id DESC
                               ) AS rn
                        FROM message m2
                        WHERE m2.conversation_id IN (:conversationIds)
                    ) ranked
                    WHERE ranked.rn = 1
                )
                """,
            nativeQuery = true)
    List<Message> findLatestForConversations(@Param("conversationIds") Collection<UUID> conversationIds);

    @Query(
            "SELECT m.conversationId, COUNT(m) FROM Message m, ConversationParticipant p "
                    + "WHERE p.conversationId = m.conversationId AND p.userId = :userId "
                    + "AND m.conversationId IN :conversationIds "
                    + "AND m.senderId <> :userId "
                    + "AND (p.lastReadAt IS NULL OR m.createdAt > p.lastReadAt) "
                    + "GROUP BY m.conversationId")
    List<Object[]> countUnreadByConversation(
            @Param("conversationIds") Collection<UUID> conversationIds,
            @Param("userId") UUID userId);
}
