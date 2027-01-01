package com.socialhub.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.socialhub.notification.client.ProfileServiceClient;
import com.socialhub.notification.consumer.NotificationEventConsumer;
import com.socialhub.notification.domain.Notification;
import com.socialhub.notification.domain.NotificationType;
import com.socialhub.notification.repository.NotificationRepository;
import com.socialhub.notification.repository.ProcessedEventRepository;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:notification_consumer_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "socialhub.outbox.enabled=true",
    "socialhub.outbox.publisher-enabled=false",
    "spring.rabbitmq.listener.simple.auto-startup=false"
})
class NotificationEventConsumerTests {

    @Autowired
    private NotificationEventConsumer consumer;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ProfileServiceClient profileServiceClient;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        processedEventRepository.deleteAll();
        when(profileServiceClient.getDisplayName(any())).thenReturn("Alice");
    }

    @Test
    void messageSentCreatesOneNotificationAndIgnoresDuplicateDelivery() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        String message =
                envelope(
                        eventId,
                        "MessageSent",
                        Map.of(
                                "messageId", UUID.randomUUID(),
                                "conversationId", conversationId,
                                "senderId", senderId,
                                "recipientId", recipientId));

        consumer.onEvent(message);
        consumer.onEvent(message);

        var notifications = notificationRepository.findAll();
        assertThat(notifications).hasSize(1);
        Notification notification = notifications.get(0);
        assertThat(notification.getUserId()).isEqualTo(recipientId);
        assertThat(notification.getType()).isEqualTo(NotificationType.MESSAGE);
        assertThat(notification.getRelatedEntityType()).isEqualTo("CONVERSATION");
        assertThat(notification.getRelatedEntityId()).isEqualTo(conversationId);
        assertThat(processedEventRepository.existsById(eventId)).isTrue();
    }

    @Test
    void storyPublishedCreatesStoryNotification() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID storyId = UUID.randomUUID();

        consumer.onEvent(
                envelope(
                        eventId,
                        "StoryPublished",
                        Map.of("storyId", storyId, "ownerId", ownerId)));

        var notifications = notificationRepository.findAll();
        assertThat(notifications).hasSize(1);
        Notification notification = notifications.get(0);
        assertThat(notification.getUserId()).isEqualTo(ownerId);
        assertThat(notification.getType()).isEqualTo(NotificationType.STORY);
        assertThat(notification.getRelatedEntityType()).isEqualTo("STORY");
        assertThat(notification.getRelatedEntityId()).isEqualTo(storyId);
    }

    private String envelope(UUID eventId, String eventType, Map<String, Object> payload)
            throws Exception {
        return objectMapper.writeValueAsString(
                Map.of(
                        "eventId", eventId,
                        "eventType", eventType,
                        "schemaVersion", 1,
                        "producer", "test",
                        "aggregateId", eventId,
                        "occurredAt", Instant.now().toString(),
                        "correlationId", "test-corr",
                        "payload", payload));
    }
}
