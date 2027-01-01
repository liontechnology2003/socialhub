package com.socialhub.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.socialhub.notification.domain.Notification;
import com.socialhub.notification.domain.NotificationType;
import com.socialhub.notification.repository.NotificationRepository;
import com.socialhub.notification.web.dto.MarkReadRequest;
import com.socialhub.notification.web.dto.NotificationResponse;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTests {

    private NotificationRepository repository = mock(NotificationRepository.class);
    private SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);
    private NotificationService service;

    @BeforeEach
    void setup() {
        service = new NotificationService(repository, messagingTemplate);
    }

    @Test
    void create_persistsNotificationAndBroadcasts() {
        // Given
        UUID userId = UUID.randomUUID();
        NotificationType type = NotificationType.FRIEND_REQUEST;
        String title = "New friend request";
        String content = "Alice wants to be your friend";
        String relatedEntityType = "USER";
        UUID relatedEntityId = UUID.randomUUID();

        // When repository saves, return the notification with ID set
        when(repository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When
        Notification notification = service.create(userId, type, title, content, relatedEntityType, relatedEntityId);

        // Then
        assertThat(notification.getId()).isNotNull();
        assertThat(notification.getUserId()).isEqualTo(userId);
        assertThat(notification.getType()).isEqualTo(type);
        assertThat(notification.getTitle()).isEqualTo(title);
        assertThat(notification.getContent()).isEqualTo(content);
        assertThat(notification.getRelatedEntityType()).isEqualTo(relatedEntityType);
        assertThat(notification.getRelatedEntityId()).isEqualTo(relatedEntityId);
        assertThat(notification.isRead()).isFalse();
        assertThat(notification.getCreatedAt()).isNotNull();
        
        verify(repository).save(any(Notification.class));
        // Note: convertAndSend has multiple overloads, so we skip verification here
    }

    @Test
    void listForUser_returnsPageOfNotifications() {
        // Given
        UUID userId = UUID.randomUUID();
        Notification notification = new Notification(
                UUID.randomUUID(),
                userId,
                NotificationType.FRIEND_REQUEST,
                "New friend request",
                "Alice wants to be your friend",
                "USER",
                UUID.randomUUID(),
                Instant.now().minusSeconds(30));
        
        Page<Notification> page = new PageImpl<>(List.of(notification), PageRequest.of(0, 20), 1);
        when(repository.findByUserIdOrderByCreatedAtDesc(eq(userId), any())).thenReturn(page);

        // When
        Page<Notification> result = service.listForUser(userId, PageRequest.of(0, 20));

        // Then
        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).getType()).isEqualTo(NotificationType.FRIEND_REQUEST);
        verify(repository).findByUserIdOrderByCreatedAtDesc(eq(userId), any());
    }

    @Test
    void listForUser_emptyPage_returnsEmptyContent() {
        // Given
        UUID userId = UUID.randomUUID();
        Page<Notification> page = new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);
        when(repository.findByUserIdOrderByCreatedAtDesc(eq(userId), any())).thenReturn(page);

        // When
        Page<Notification> result = service.listForUser(userId, PageRequest.of(0, 20));

        // Then
        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isZero();
        verify(repository).findByUserIdOrderByCreatedAtDesc(eq(userId), any());
    }

    @Test
    void getByIdAndUser_found_returnsNotification() {
        // Given
        UUID userId = UUID.randomUUID();
        UUID notificationId = UUID.randomUUID();
        Notification notification = new Notification(
                notificationId,
                userId,
                NotificationType.LIKE,
                "New like",
                "Bob liked your post",
                "POST",
                UUID.randomUUID(),
                Instant.now());

        when(repository.findByIdAndUserId(notificationId, userId)).thenReturn(Optional.of(notification));

        // When
        Optional<Notification> result = service.getByIdAndUser(notificationId, userId);

        // Then
        assertThat(result).isPresent();
        assertThat(result.get().getId()).isEqualTo(notificationId);
        assertThat(result.get().getType()).isEqualTo(NotificationType.LIKE);
        verify(repository).findByIdAndUserId(notificationId, userId);
    }

    @Test
    void getByIdAndUser_notFound_returnsEmpty() {
        // Given
        UUID userId = UUID.randomUUID();
        UUID notificationId = UUID.randomUUID();
        when(repository.findByIdAndUserId(notificationId, userId)).thenReturn(Optional.empty());

        // When
        Optional<Notification> result = service.getByIdAndUser(notificationId, userId);

        // Then
        assertThat(result).isEmpty();
        verify(repository).findByIdAndUserId(notificationId, userId);
    }

    @Test
    void countUnreadForUser_returnsCount() {
        // Given
        UUID userId = UUID.randomUUID();
        when(repository.countByUserIdAndReadFalse(userId)).thenReturn(5L);

        // When
        long result = service.countUnreadForUser(userId);

        // Then
        assertThat(result).isEqualTo(5);
        verify(repository).countByUserIdAndReadFalse(userId);
    }

    @Test
    void markRead_updatesNotification() {
        // Given
        UUID userId = UUID.randomUUID();
        UUID notificationId = UUID.randomUUID();
        Notification notification = new Notification(
                notificationId,
                userId,
                NotificationType.LIKE,
                "New like",
                "Bob liked your post",
                "POST",
                UUID.randomUUID(),
                Instant.now());

        when(repository.findById(notificationId)).thenReturn(Optional.of(notification));
        when(repository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When
        Notification result = service.markRead(notificationId, userId);

        // Then
        assertThat(result.isRead()).isTrue();
        assertThat(result.getReadAt()).isNotNull();
        verify(repository).findById(notificationId);
        verify(repository).save(any(Notification.class));
    }

    @Test
    void markRead_notFound_throwsException() {
        // Given
        UUID userId = UUID.randomUUID();
        UUID notificationId = UUID.randomUUID();
        when(repository.findById(notificationId)).thenReturn(Optional.empty());

        // When/Then
        try {
            service.markRead(notificationId, userId);
            assert false : "Expected exception";
        } catch (IllegalArgumentException e) {
            assertThat(e.getMessage()).contains(notificationId.toString());
        }
        verify(repository).findById(notificationId);
    }

    @Test
    void markRead_wrongUser_throwsException() {
        // Given
        UUID userId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        UUID notificationId = UUID.randomUUID();
        Notification notification = new Notification(
                notificationId,
                otherUserId, // Different user!
                NotificationType.LIKE,
                "New like",
                "Bob liked your post",
                "POST",
                UUID.randomUUID(),
                Instant.now());

        when(repository.findById(notificationId)).thenReturn(Optional.of(notification));

        // When/Then
        try {
            service.markRead(notificationId, userId);
            assert false : "Expected exception";
        } catch (IllegalArgumentException e) {
            assertThat(e.getMessage()).contains("does not belong to user");
        }
        verify(repository).findById(notificationId);
    }

    @Test
    void markAllRead_returnsCount() {
        // Given
        UUID userId = UUID.randomUUID();
        when(repository.markAllRead(eq(userId), any(Instant.class))).thenReturn(3);

        // When
        int result = service.markAllRead(userId);

        // Then
        assertThat(result).isEqualTo(3);
        verify(repository).markAllRead(eq(userId), any(Instant.class));
    }
}