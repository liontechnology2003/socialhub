package com.socialhub.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.socialhub.messaging.client.MediaClient;
import com.socialhub.messaging.client.MessagingPolicyClient;
import com.socialhub.messaging.client.RelationshipClient;
import com.socialhub.messaging.client.RelationshipClient.RelationshipContext;
import com.socialhub.messaging.domain.Message;
import com.socialhub.messaging.domain.MessageType;
import com.socialhub.messaging.repository.MessageRepository;
import com.socialhub.platform.common.web.ApiException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:messaging_api_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "socialhub.outbox.enabled=true",
    "socialhub.outbox.publisher-enabled=false",
    "spring.rabbitmq.listener.simple.auto-startup=false",
    "socialhub.messaging.max-message-length=20"
})
class MessagingApiTests {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MessageRepository messageRepository;

    @MockitoBean
    private RelationshipClient relationshipClient;

    @MockitoBean
    private MessagingPolicyClient messagingPolicyClient;

    @MockitoBean
    private MediaClient mediaClient;

    private MockMvc mockMvc;
    private final Map<UUID, RelationshipContext> relationships = new HashMap<>();
    private final Map<UUID, String> permissions = new HashMap<>();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        jdbcTemplate.update("delete from outbox_event");
        jdbcTemplate.update("delete from message");
        jdbcTemplate.update("delete from conversation_participant");
        jdbcTemplate.update("delete from conversation");
        relationships.clear();
        permissions.clear();

        when(relationshipClient.getContext(any())).thenAnswer(invocation -> relationships.getOrDefault(
                invocation.getArgument(0), new RelationshipContext(false, false, false, false)));
        when(messagingPolicyClient.findMessagePermission(any())).thenAnswer(invocation -> {
            UUID target = invocation.getArgument(0);
            return Optional.ofNullable(permissions.get(target));
        });
    }

    @Test
    void conversationCreationEnforcesBlocksAndPermissions() throws Exception {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        RequestPostProcessor aliceJwt = jwtUser(alice);

        relationships.put(bob, new RelationshipContext(false, false, false, true));
        mockMvc.perform(post("/api/v1/conversations")
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otherUserId\":\"%s\"}".formatted(bob)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CONVERSATION_FORBIDDEN"));

        relationships.put(bob, new RelationshipContext(false, false, false, false));
        permissions.put(bob, "NOBODY");
        mockMvc.perform(post("/api/v1/conversations")
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otherUserId\":\"%s\"}".formatted(bob)))
                .andExpect(status().isForbidden());

        permissions.put(bob, "FOLLOWERS");
        mockMvc.perform(post("/api/v1/conversations")
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otherUserId\":\"%s\"}".formatted(bob)))
                .andExpect(status().isForbidden());

        relationships.put(bob, new RelationshipContext(false, true, false, false));
        MvcResult created = mockMvc.perform(post("/api/v1/conversations")
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otherUserId\":\"%s\"}".formatted(bob)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("DIRECT"))
                .andReturn();
        String conversationId = json(created).get("id").asString();

        // Repeating the request returns the same conversation (deterministic direct key).
        MvcResult repeat = mockMvc.perform(post("/api/v1/conversations")
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otherUserId\":\"%s\"}".formatted(bob)))
                .andExpect(status().isCreated())
                .andReturn();
        assertThat(json(repeat).get("id").asString()).isEqualTo(conversationId);
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from conversation where type = 'DIRECT'", Integer.class))
                .isEqualTo(1);

        UUID unknown = UUID.randomUUID();
        mockMvc.perform(post("/api/v1/conversations")
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otherUserId\":\"%s\"}".formatted(unknown)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));

        mockMvc.perform(post("/api/v1/conversations")
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otherUserId\":\"%s\"}".formatted(alice)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void messageSendEnforcesMembershipBlocksAndValidation() throws Exception {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        UUID charlie = UUID.randomUUID();
        permissions.put(bob, "EVERYONE");
        String conversationId = createConversation(alice, bob);
        RequestPostProcessor aliceJwt = jwtUser(alice);
        RequestPostProcessor charlieJwt = jwtUser(charlie);

        // Non-participants see 404 to avoid leaking conversation existence (D2).
        mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
                        .with(charlieJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"intruder\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CONVERSATION_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/conversations/{id}/messages", conversationId).with(charlieJwt))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CONVERSATION_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/conversations/{id}", conversationId).with(charlieJwt))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CONVERSATION_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/conversations/{id}/messages/cursor", conversationId).with(charlieJwt))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CONVERSATION_NOT_FOUND"));

        mockMvc.perform(post("/api/v1/conversations/{id}/messages", UUID.randomUUID())
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"hello\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CONVERSATION_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/conversations/{id}", UUID.randomUUID()).with(aliceJwt))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CONVERSATION_NOT_FOUND"));

        mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"%s\"}".formatted("x".repeat(21))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"  hello  \"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.content").value("hello"));

        relationships.put(bob, new RelationshipContext(false, false, false, true));
        mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"blocked\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CONVERSATION_FORBIDDEN"));
    }

    @Test
    void readWatermarkDriveUnreadCounts() throws Exception {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        permissions.put(bob, "EVERYONE");
        String conversationId = createConversation(alice, bob);
        UUID conversationUuid = UUID.fromString(conversationId);
        RequestPostProcessor aliceJwt = jwtUser(alice);

        Instant t1 = Instant.parse("2026-01-01T00:00:01Z");
        UUID m1 = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID m2 = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID m3 = UUID.fromString("00000000-0000-0000-0000-000000000003");
        UUID m4 = UUID.fromString("00000000-0000-0000-0000-000000000004");
        insertMessage(m1, conversationUuid, bob, "one", t1);
        insertMessage(m2, conversationUuid, alice, "two", t1.plusSeconds(1));
        insertMessage(m3, conversationUuid, bob, "three", t1.plusSeconds(2));
        insertMessage(m4, conversationUuid, bob, "four", t1.plusSeconds(3));

        mockMvc.perform(get("/api/v1/conversations").with(aliceJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(conversationId))
                .andExpect(jsonPath("$[0].unreadCount").value(3))
                .andExpect(jsonPath("$[0].lastMessage.id").value(m4.toString()));

        mockMvc.perform(patch("/api/v1/conversations/{id}/messages/{messageId}/read", conversationId, m2)
                        .with(aliceJwt))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/conversations").with(aliceJwt))
                .andExpect(jsonPath("$[0].unreadCount").value(2));

        // Repeat mark-read is idempotent.
        mockMvc.perform(patch("/api/v1/conversations/{id}/messages/{messageId}/read", conversationId, m2)
                        .with(aliceJwt))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/conversations").with(aliceJwt))
                .andExpect(jsonPath("$[0].unreadCount").value(2));

        mockMvc.perform(patch("/api/v1/conversations/{id}/messages/{messageId}/read", conversationId, m4)
                        .with(aliceJwt))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/conversations").with(aliceJwt))
                .andExpect(jsonPath("$[0].unreadCount").value(0));

        // Message from another conversation is rejected.
        UUID other = UUID.randomUUID();
        permissions.put(other, "EVERYONE");
        String secondConversationId = createConversation(alice, other);
        UUID foreignMessage = UUID.randomUUID();
        insertMessage(foreignMessage, UUID.fromString(secondConversationId), other, "foreign", t1);

        mockMvc.perform(patch("/api/v1/conversations/{id}/messages/{messageId}/read", conversationId, foreignMessage)
                        .with(aliceJwt))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MESSAGE_NOT_FOUND"));
    }

    @Test
    void inboxOrdersByRecentActivityAndCursorPaginationIsStable() throws Exception {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        UUID carol = UUID.randomUUID();
        permissions.put(bob, "EVERYONE");
        permissions.put(carol, "EVERYONE");
        String firstConversation = createConversation(alice, bob);
        String secondConversation = createConversation(alice, carol);
        RequestPostProcessor aliceJwt = jwtUser(alice);

        Instant base = Instant.parse("2026-02-01T00:00:00Z");
        List<UUID> ids = List.of(
                UUID.fromString("00000000-0000-0000-0000-000000000011"),
                UUID.fromString("00000000-0000-0000-0000-000000000012"),
                UUID.fromString("00000000-0000-0000-0000-000000000013"),
                UUID.fromString("00000000-0000-0000-0000-000000000014"),
                UUID.fromString("00000000-0000-0000-0000-000000000015"));
        UUID first = UUID.fromString(firstConversation);
        insertMessage(ids.get(0), first, bob, "m1", base);
        insertMessage(ids.get(1), first, bob, "m2", base.plusSeconds(1));
        // Tie on timestamp: id 13 sorts after 12 in descending order.
        insertMessage(ids.get(2), first, bob, "m3", base.plusSeconds(1));
        insertMessage(ids.get(3), first, bob, "m4", base.plusSeconds(2));
        insertMessage(ids.get(4), first, bob, "m5", base.plusSeconds(3));

        // Second conversation got the most recent activity.
        insertMessage(UUID.randomUUID(), UUID.fromString(secondConversation), carol, "latest", base.plusSeconds(4));
        mockMvc.perform(get("/api/v1/conversations").with(aliceJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(secondConversation))
                .andExpect(jsonPath("$[1].id").value(firstConversation));

        // Traverse the first conversation in pages of 2.
        MvcResult page1 = mockMvc.perform(get("/api/v1/conversations/{id}/messages/cursor", firstConversation)
                        .param("limit", "2")
                        .with(aliceJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(ids.get(4).toString()))
                .andExpect(jsonPath("$.items[1].id").value(ids.get(3).toString()))
                .andExpect(jsonPath("$.nextCursor").isString())
                .andReturn();
        String cursor = json(page1).get("nextCursor").asString();

        MvcResult page2 = mockMvc.perform(get("/api/v1/conversations/{id}/messages/cursor", firstConversation)
                        .param("limit", "2")
                        .param("before", cursor)
                        .with(aliceJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(ids.get(2).toString()))
                .andExpect(jsonPath("$.items[1].id").value(ids.get(1).toString()))
                .andReturn();
        cursor = json(page2).get("nextCursor").asString();

        mockMvc.perform(get("/api/v1/conversations/{id}/messages/cursor", firstConversation)
                        .param("limit", "2")
                        .param("before", cursor)
                        .with(aliceJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(ids.get(0).toString()))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());

        mockMvc.perform(get("/api/v1/conversations/{id}/messages/cursor", firstConversation)
                        .param("before", "not-a-cursor")
                        .with(aliceJwt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/conversations/{id}/messages/cursor", firstConversation)
                        .param("limit", "500")
                        .with(aliceJwt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void dependencyFailureFailsClosedWithServiceUnavailable() throws Exception {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        RequestPostProcessor aliceJwt = jwtUser(alice);

        org.mockito.Mockito.doThrow(new ApiException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "SOCIAL_GRAPH_SERVICE_UNAVAILABLE",
                        "Relationships could not be verified."))
                .when(relationshipClient)
                .getContext(any());
        mockMvc.perform(post("/api/v1/conversations")
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otherUserId\":\"%s\"}".formatted(bob)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SOCIAL_GRAPH_SERVICE_UNAVAILABLE"));

        // Restore healthy relationship, then fail the permission lookup.
        org.mockito.Mockito.doReturn(new RelationshipContext(false, false, false, false))
                .when(relationshipClient)
                .getContext(any());
        org.mockito.Mockito.doThrow(new ApiException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "PROFILE_SERVICE_UNAVAILABLE",
                        "Messaging permissions could not be verified."))
                .when(messagingPolicyClient)
                .findMessagePermission(any());
        mockMvc.perform(post("/api/v1/conversations")
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otherUserId\":\"%s\"}".formatted(bob)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("PROFILE_SERVICE_UNAVAILABLE"));

        // Restore permission, create conversation, then fail social-graph on send.
        org.mockito.Mockito.doReturn(Optional.of("EVERYONE"))
                .when(messagingPolicyClient)
                .findMessagePermission(any());
        String conversationId = createConversation(alice, bob);
        org.mockito.Mockito.doThrow(new ApiException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "SOCIAL_GRAPH_SERVICE_UNAVAILABLE",
                        "Relationships could not be verified."))
                .when(relationshipClient)
                .getContext(any());
        mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"hello\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SOCIAL_GRAPH_SERVICE_UNAVAILABLE"));
    }

    @Test
    void mediaAndAudioMessagesPersistDurationAndAppearInHistoryAndInbox() throws Exception {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        RequestPostProcessor aliceJwt = jwtUser(alice);
        RequestPostProcessor bobJwt = jwtUser(bob);

        permissions.put(bob, "EVERYONE");
        String conversationId = createConversation(alice, bob);

        UUID photoId = UUID.randomUUID();
        UUID audioId = UUID.randomUUID();
        when(mediaClient.validateMedia(photoId, alice)).thenReturn(true);
        when(mediaClient.validateMedia(audioId, alice)).thenReturn(true);

        mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mediaId\":\"%s\",\"caption\":\"  Check this  \"}".formatted(photoId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.messageType").value("MEDIA"))
                .andExpect(jsonPath("$.mediaId").value(photoId.toString()))
                .andExpect(jsonPath("$.content").value("Check this"));

        mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mediaId\":\"%s\",\"durationSeconds\":14}".formatted(audioId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.messageType").value("AUDIO"))
                .andExpect(jsonPath("$.mediaId").value(audioId.toString()))
                .andExpect(jsonPath("$.durationSeconds").value(14));

        // Negative duration and unvalidated media are rejected.
        mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mediaId\":\"%s\",\"durationSeconds\":-2}".formatted(audioId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        UUID invalidMedia = UUID.randomUUID();
        when(mediaClient.validateMedia(invalidMedia, alice)).thenReturn(false);
        mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mediaId\":\"%s\"}".formatted(invalidMedia)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // Cursor history preserves durationSeconds and inbox summary exposes messageType.
        mockMvc.perform(get("/api/v1/conversations/{id}/messages/cursor", conversationId)
                        .with(bobJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].messageType").value("AUDIO"))
                .andExpect(jsonPath("$.items[0].durationSeconds").value(14))
                .andExpect(jsonPath("$.items[1].messageType").value("MEDIA"));

        mockMvc.perform(get("/api/v1/conversations")
                        .with(bobJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].lastMessage.messageType").value("AUDIO"));
    }

    private String createConversation(UUID requester, UUID other) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/conversations")
                        .with(jwtUser(requester))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otherUserId\":\"%s\"}".formatted(other)))
                .andExpect(status().isCreated())
                .andReturn();
        return json(result).get("id").asString();
    }

    private void insertMessage(UUID id, UUID conversationId, UUID senderId, String content, Instant createdAt) {
        messageRepository.save(new Message(id, conversationId, senderId, content, MessageType.TEXT, createdAt, null));
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private static RequestPostProcessor jwtUser(UUID userId) {
        return jwt().jwt(jwt -> jwt.subject(userId.toString()).claim("username", "user"));
    }
}
