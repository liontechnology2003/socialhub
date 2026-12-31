package com.socialhub.messaging.repository;

import com.socialhub.messaging.domain.Message;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Data access for {@link Message} entities. */
@Repository
public interface MessageRepository extends JpaRepository<Message, UUID> {

    Page<Message> findByConversationIdOrderByCreatedAtDesc(UUID conversationId, Pageable pageable);

    List<Message> findByConversationIdAndCreatedAtAfter(UUID conversationId, java.time.Instant after);

    boolean existsByIdAndConversationId(UUID id, UUID conversationId);

    Optional<Message> findFirstByConversationIdOrderByCreatedAtDescIdDesc(UUID conversationId);

    long countByConversationIdAndSenderIdNot(UUID conversationId, UUID senderId);

    long countByConversationIdAndSenderIdNotAndCreatedAtAfter(UUID conversationId, UUID senderId, Instant after);
}
