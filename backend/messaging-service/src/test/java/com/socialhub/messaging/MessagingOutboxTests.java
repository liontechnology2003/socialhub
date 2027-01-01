package com.socialhub.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.socialhub.messaging.client.RelationshipClient;
import com.socialhub.messaging.client.RelationshipClient.RelationshipContext;
import com.socialhub.messaging.domain.Conversation;
import com.socialhub.messaging.domain.ConversationParticipant;
import com.socialhub.messaging.domain.ConversationType;
import com.socialhub.messaging.repository.ConversationParticipantRepository;
import com.socialhub.messaging.repository.ConversationRepository;
import com.socialhub.messaging.service.MessageService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:messaging_outbox_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "socialhub.outbox.enabled=true",
    "socialhub.outbox.publisher-enabled=false",
    "spring.rabbitmq.listener.simple.auto-startup=false"
})
class MessagingOutboxTests {

    @Autowired
    private MessageService messageService;

    @Autowired
    private ConversationRepository conversationRepository;

    @Autowired
    private ConversationParticipantRepository participantRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private RelationshipClient relationshipClient;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("delete from outbox_event");
        jdbcTemplate.update("delete from message");
        jdbcTemplate.update("delete from conversation_participant");
        jdbcTemplate.update("delete from conversation");
        when(relationshipClient.getContext(any()))
                .thenReturn(new RelationshipContext(false, false, false, false));
    }

    @Test
    void directMessageEnqueuesMessageSentForRecipientWithoutBody() throws Exception {
        UUID sender = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        UUID conversationId = createConversation(ConversationType.DIRECT, sender, recipient);

        var message = messageService.sendMessageForUser(sender, conversationId, "secret message body");

        List<String> envelopes =
                jdbcTemplate.queryForList(
                        "select envelope from outbox_event where event_type = 'MessageSent'", String.class);
        assertThat(envelopes).hasSize(1);

        JsonNode envelope = objectMapper.readTree(envelopes.get(0));
        assertThat(envelope.get("eventType").asString()).isEqualTo("MessageSent");
        JsonNode payload = envelope.get("payload");
        assertThat(payload.get("conversationId").asString()).isEqualTo(conversationId.toString());
        assertThat(payload.get("senderId").asString()).isEqualTo(sender.toString());
        assertThat(payload.get("recipientId").asString()).isEqualTo(recipient.toString());
        assertThat(payload.get("messageId").asString()).isEqualTo(message.getId().toString());
        assertThat(envelopes.get(0)).doesNotContain("secret message body");
    }

    @Test
    void groupConversationEnqueuesMessageSentForEachNonSenderParticipant() {
        UUID sender = UUID.randomUUID();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID conversationId = createConversation(ConversationType.GROUP, sender, first, second);

        messageService.sendMessageForUser(sender, conversationId, "hello group");

        List<String> envelopes =
                jdbcTemplate.queryForList(
                        "select envelope from outbox_event where event_type = 'MessageSent'", String.class);
        assertThat(envelopes).hasSize(2);
        assertThat(envelopes)
                .extracting(
                        raw -> {
                            try {
                                return objectMapper
                                        .readTree(raw)
                                        .get("payload")
                                        .get("recipientId")
                                        .asString();
                            } catch (Exception ex) {
                                throw new RuntimeException(ex);
                            }
                        })
                .containsExactlyInAnyOrder(first.toString(), second.toString());
    }

    private UUID createConversation(ConversationType type, UUID... participants) {
        Instant now = Instant.now();
        UUID conversationId = UUID.randomUUID();
        conversationRepository.save(
                new Conversation(conversationId, type, "GROUP".equals(type.name()) ? "Group" : null, now, now));
        for (UUID participant : participants) {
            participantRepository.save(new ConversationParticipant(conversationId, participant, now, null));
        }
        return conversationId;
    }
}
