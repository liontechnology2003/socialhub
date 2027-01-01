package com.socialhub.feed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.socialhub.feed.client.ContentServiceClient;
import com.socialhub.feed.domain.FeedEntry;
import com.socialhub.feed.messaging.FeedEventListener;
import com.socialhub.feed.repository.FeedEntryRepository;
import com.socialhub.platform.common.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:feed_api_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "spring.rabbitmq.listener.simple.auto-startup=false"
})
class FeedApiTests {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private FeedEventListener listener;

    @Autowired
    private FeedEntryRepository feedEntryRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ContentServiceClient contentServiceClient;

    private MockMvc mockMvc;
    private final Map<UUID, JsonNode> authorizedPosts = new HashMap<>();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        feedEntryRepository.deleteAll();
        authorizedPosts.clear();
        when(contentServiceClient.getAuthorizedPost(any())).thenAnswer(invocation -> {
            UUID postId = invocation.getArgument(0);
            return Optional.ofNullable(authorizedPosts.get(postId));
        });
    }

    @Test
    void eventDrivenFanoutPaginationReauthorizationAndIdempotencyWork() throws Exception {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        UUID carol = UUID.randomUUID();

        // Bob follows Alice; Carol is friends with Alice.
        listener.onEvent(envelope(
                UUID.randomUUID(),
                "FollowAccepted",
                Instant.parse("2026-12-30T10:00:00Z"),
                Map.of("followerId", bob, "followeeId", alice)));
        listener.onEvent(envelope(
                UUID.randomUUID(),
                "FriendshipEstablished",
                Instant.parse("2026-12-30T10:01:00Z"),
                Map.of("userLowId", alice, "userHighId", carol)));

        UUID post1 = UUID.randomUUID();
        UUID post2 = UUID.randomUUID();
        UUID onlyMePost = UUID.randomUUID();
        UUID duplicateEventId = UUID.randomUUID();

        String publish1 = envelope(
                duplicateEventId,
                "PostPublished",
                Instant.parse("2026-12-30T10:05:00Z"),
                Map.of(
                        "postId", post1,
                        "authorId", alice,
                        "audience", "PUBLIC",
                        "createdAt", "2026-12-30T10:05:00Z"));
        listener.onEvent(publish1);
        // Duplicate delivery is idempotent (SRS §14.2 #13).
        listener.onEvent(publish1);
        assertThat(feedEntryRepository.findAll().stream()
                        .filter(e -> e.getOwnerUserId().equals(bob) && e.getPostId().equals(post1))
                        .count())
                .isEqualTo(1);

        listener.onEvent(envelope(
                UUID.randomUUID(),
                "PostPublished",
                Instant.parse("2026-12-30T10:06:00Z"),
                Map.of(
                        "postId", post2,
                        "authorId", alice,
                        "audience", "FRIENDS",
                        "createdAt", "2026-12-30T10:06:00Z")));
        listener.onEvent(envelope(
                UUID.randomUUID(),
                "PostPublished",
                Instant.parse("2026-12-30T10:07:00Z"),
                Map.of(
                        "postId", onlyMePost,
                        "authorId", alice,
                        "audience", "ONLY_ME",
                        "createdAt", "2026-12-30T10:07:00Z")));

        authorizedPosts.put(post1, objectMapper.readTree("{\"id\":\"" + post1 + "\",\"body\":\"one\"}"));
        // post2 is hidden from Bob by Content Service re-authorization (BR-23).

        MvcResult page1 = mockMvc.perform(get("/api/v1/feed")
                        .param("limit", "1")
                        .with(jwtUser(bob)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasMore").value(true))
                .andReturn();
        JsonNode p1Json = json(page1);
        assertThat(p1Json.get("items").size()).isEqualTo(0);
        String cursor = p1Json.get("nextCursor").asString();

        mockMvc.perform(get("/api/v1/feed")
                        .param("limit", "1")
                        .param("cursor", cursor)
                        .with(jwtUser(bob)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasMore").value(false))
                .andExpect(jsonPath("$.items[0].id").value(post1.toString()));

        // Carol sees both post1 and post2 if Content Service authorizes them.
        authorizedPosts.put(post2, objectMapper.readTree("{\"id\":\"" + post2 + "\",\"body\":\"two\"}"));
        mockMvc.perform(get("/api/v1/feed").with(jwtUser(carol)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(post2.toString()))
                .andExpect(jsonPath("$.items[1].id").value(post1.toString()));

        // Block removes Bob's feed entries from Alice.
        listener.onEvent(envelope(
                UUID.randomUUID(),
                "UserBlocked",
                Instant.parse("2026-12-30T10:08:00Z"),
                Map.of("blockerId", alice, "blockedId", bob)));
        mockMvc.perform(get("/api/v1/feed").with(jwtUser(bob)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));

        // Fails closed when Content Service is unavailable.
        when(contentServiceClient.getAuthorizedPost(any()))
                .thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "CONTENT_SERVICE_UNAVAILABLE", "Down"));
        mockMvc.perform(get("/api/v1/feed").with(jwtUser(carol)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("CONTENT_SERVICE_UNAVAILABLE"));
    }

    @Test
    void postUpdatedReconcilesAudienceCandidatesAndIsIdempotent() throws Exception {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        UUID carol = UUID.randomUUID();

        listener.onEvent(envelope(
                UUID.randomUUID(),
                "FollowAccepted",
                Instant.parse("2026-12-30T11:00:00Z"),
                Map.of("followerId", bob, "followeeId", alice)));
        listener.onEvent(envelope(
                UUID.randomUUID(),
                "FriendshipEstablished",
                Instant.parse("2026-12-30T11:01:00Z"),
                Map.of("userLowId", alice, "userHighId", carol)));

        UUID postId = UUID.randomUUID();
        listener.onEvent(envelope(
                UUID.randomUUID(),
                "PostPublished",
                Instant.parse("2026-12-30T11:05:00Z"),
                Map.of(
                        "postId", postId,
                        "authorId", alice,
                        "audience", "PUBLIC",
                        "createdAt", "2026-12-30T11:05:00Z")));
        assertThat(feedEntryRepository.findByPostId(postId))
                .extracting(FeedEntry::getOwnerUserId)
                .containsExactlyInAnyOrder(alice, bob, carol);

        // Narrowing to ONLY_ME keeps only the author's entry.
        listener.onEvent(envelope(
                UUID.randomUUID(),
                "PostUpdated",
                Instant.parse("2026-12-30T11:06:00Z"),
                Map.of("postId", postId, "authorId", alice, "audience", "ONLY_ME")));
        assertThat(feedEntryRepository.findByPostId(postId))
                .extracting(FeedEntry::getOwnerUserId)
                .containsExactly(alice);

        // Widening to FRIENDS adds the friend but not the follow-only user.
        listener.onEvent(envelope(
                UUID.randomUUID(),
                "PostUpdated",
                Instant.parse("2026-12-30T11:07:00Z"),
                Map.of("postId", postId, "authorId", alice, "audience", "FRIENDS")));
        assertThat(feedEntryRepository.findByPostId(postId))
                .extracting(FeedEntry::getOwnerUserId)
                .containsExactlyInAnyOrder(alice, carol);

        UUID widenEventId = UUID.randomUUID();
        String widen = envelope(
                widenEventId,
                "PostUpdated",
                Instant.parse("2026-12-30T11:08:00Z"),
                Map.of("postId", postId, "authorId", alice, "audience", "PUBLIC"));
        listener.onEvent(widen);
        listener.onEvent(widen);
        assertThat(feedEntryRepository.findByPostId(postId))
                .extracting(FeedEntry::getOwnerUserId)
                .containsExactlyInAnyOrder(alice, bob, carol);
    }

    @Test
    void profilePrivacyChangedRemovesStaleFeedEntriesWithoutRelationships() throws Exception {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();

        listener.onEvent(envelope(
                UUID.randomUUID(),
                "FollowAccepted",
                Instant.parse("2026-12-30T12:00:00Z"),
                Map.of("followerId", bob, "followeeId", alice)));
        UUID postId = UUID.randomUUID();
        Instant postCreatedAt = Instant.parse("2026-12-30T12:05:00Z");
        listener.onEvent(envelope(
                UUID.randomUUID(),
                "PostPublished",
                postCreatedAt,
                Map.of(
                        "postId", postId,
                        "authorId", alice,
                        "audience", "PUBLIC",
                        "createdAt", postCreatedAt.toString())));

        // Simulate a stale candidate whose owner has no edge to the author.
        feedEntryRepository.save(
                new FeedEntry(UUID.randomUUID(), stranger, postId, alice, postCreatedAt, Instant.now()));
        assertThat(feedEntryRepository.findByPostId(postId))
                .extracting(FeedEntry::getOwnerUserId)
                .containsExactlyInAnyOrder(alice, bob, stranger);

        listener.onEvent(envelope(
                UUID.randomUUID(),
                "ProfilePrivacyChanged",
                Instant.parse("2026-12-30T12:06:00Z"),
                Map.of("userId", alice, "accountVisibility", "PRIVATE")));

        assertThat(feedEntryRepository.findByPostId(postId))
                .extracting(FeedEntry::getOwnerUserId)
                .containsExactlyInAnyOrder(alice, bob);
    }

    private String envelope(UUID eventId, String eventType, Instant occurredAt, Map<String, Object> payload)
            throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "eventId", eventId,
                "eventType", eventType,
                "schemaVersion", 1,
                "producer", "test",
                "aggregateId", eventId,
                "occurredAt", occurredAt.toString(),
                "correlationId", "test-corr",
                "payload", payload));
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private static RequestPostProcessor jwtUser(UUID userId) {
        return jwt().jwt(jwt -> jwt.subject(userId.toString()).claim("username", "user-" + userId));
    }
}
