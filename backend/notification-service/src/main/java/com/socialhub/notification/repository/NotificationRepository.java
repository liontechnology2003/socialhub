package com.socialhub.notification.repository;

import com.socialhub.notification.domain.Notification;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Data access for {@link Notification} entities. */
@Repository
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    Page<Notification> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    @Query(
            value = """
                SELECT n FROM Notification n
                WHERE n.userId = :userId AND n.read = FALSE
                ORDER BY n.createdAt DESC
                """)
    List<Notification> findUnreadByUserId(@Param("userId") UUID userId);

    long countByUserIdAndReadFalse(UUID userId);

    Optional<Notification> findByIdAndUserId(UUID id, UUID userId);

    @Modifying
    @Query(
            value = """
                UPDATE Notification n
                SET n.read = TRUE, n.readAt = :readAt
                WHERE n.userId = :userId AND n.read = FALSE
                """)
    int markAllRead(@Param("userId") UUID userId, @Param("readAt") Instant readAt);
}
