package com.socialhub.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.socialhub.messaging.client.MessagingPolicyClient;
import com.socialhub.messaging.client.RelationshipClient;
import com.socialhub.messaging.client.RelationshipClient.RelationshipContext;
import com.socialhub.messaging.domain.Conversation;
import com.socialhub.messaging.service.ConversationService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:messaging_concurrency_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "socialhub.outbox.enabled=true",
    "socialhub.outbox.publisher-enabled=false",
    "spring.rabbitmq.listener.simple.auto-startup=false"
})
class DirectConversationConcurrencyTests {

    @Autowired
    private ConversationService conversationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private RelationshipClient relationshipClient;

    @MockitoBean
    private MessagingPolicyClient messagingPolicyClient;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("delete from outbox_event");
        jdbcTemplate.update("delete from message");
        jdbcTemplate.update("delete from conversation_participant");
        jdbcTemplate.update("delete from conversation");
        when(relationshipClient.getContext(any()))
                .thenReturn(new RelationshipContext(false, false, false, false));
        when(messagingPolicyClient.findMessagePermission(any())).thenReturn(Optional.of("EVERYONE"));
    }

    @Test
    void concurrentDirectConversationCreationYieldsOneConversation() throws Exception {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Conversation>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < 2; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return conversationService.createDirectConversationForUser(alice, bob);
                }));
            }
            ready.await();
            start.countDown();
            UUID firstId = futures.get(0).get().getId();
            UUID secondId = futures.get(1).get().getId();
            assertThat(firstId).isEqualTo(secondId);
        } finally {
            executor.shutdownNow();
        }

        Integer conversationCount = jdbcTemplate.queryForObject(
                "select count(*) from conversation where type = 'DIRECT'", Integer.class);
        assertThat(conversationCount).isEqualTo(1);
        Integer participantCount = jdbcTemplate.queryForObject(
                "select count(*) from conversation_participant", Integer.class);
        assertThat(participantCount).isEqualTo(2);
    }

}
