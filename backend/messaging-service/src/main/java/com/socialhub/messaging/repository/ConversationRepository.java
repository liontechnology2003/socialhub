package com.socialhub.messaging.repository;

import com.socialhub.messaging.domain.Conversation;
import com.socialhub.messaging.domain.ConversationType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Data access for {@link Conversation} entities. */
@Repository
public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    @Query(
            value = """
                SELECT c FROM Conversation c
                WHERE c.id IN (
                    SELECT p.conversationId FROM ConversationParticipant p WHERE p.userId = :userId
                )
                ORDER BY c.updatedAt DESC
                """)
    List<Conversation> findByParticipant(@Param("userId") UUID userId);

    @Query(
            value = """
                SELECT c FROM Conversation c
                WHERE c.id = :id
                  AND EXISTS (
                    SELECT p FROM ConversationParticipant p
                    WHERE p.conversationId = c.id AND p.userId = :userId
                  )
                """)
    Optional<Conversation> findByIdWithParticipant(@Param("id") UUID id, @Param("userId") UUID userId);

    boolean existsByIdAndType(UUID id, ConversationType type);

    Optional<Conversation> findByDirectKey(String directKey);
}
