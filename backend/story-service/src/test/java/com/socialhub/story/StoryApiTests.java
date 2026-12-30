package com.socialhub.story;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.socialhub.platform.common.web.ApiException;
import com.socialhub.story.client.MediaServiceClient;
import com.socialhub.story.client.MediaServiceClient.MediaInfo;
import com.socialhub.story.client.ProfileServiceClient;
import com.socialhub.story.client.ProfileServiceClient.UserProfileInfo;
import com.socialhub.story.client.RelationshipClient;
import com.socialhub.story.client.RelationshipClient.RelationshipContext;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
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
    "spring.datasource.url=jdbc:h2:mem:story_api_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "socialhub.outbox.enabled=true",
    "socialhub.outbox.publisher-enabled=false",
    "spring.rabbitmq.listener.simple.auto-startup=false"
})
class StoryApiTests {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private MediaServiceClient mediaServiceClient;

    @MockitoBean
    private ProfileServiceClient profileServiceClient;

    @MockitoBean
    private RelationshipClient relationshipClient;

    private MockMvc mockMvc;
    private final Map<UUID, UserProfileInfo> profiles = new HashMap<>();
    private final Map<UUID, MediaInfo> mediaAssets = new HashMap<>();
    private final Map<UUID, RelationshipContext> relationships = new HashMap<>();
    private Set<UUID> connectedAuthors = Set.of();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        profiles.clear();
        mediaAssets.clear();
        relationships.clear();
        connectedAuthors = Set.of();

        when(profileServiceClient.getUser(any())).thenAnswer(invocation -> {
            UUID id = invocation.getArgument(0);
            UserProfileInfo info = profiles.get(id);
            if (info == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found");
            }
            return info;
        });
        when(mediaServiceClient.getMedia(any())).thenAnswer(invocation -> {
            UUID id = invocation.getArgument(0);
            MediaInfo info = mediaAssets.get(id);
            if (info == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "MEDIA_NOT_FOUND", "Media not found");
            }
            return info;
        });
        when(relationshipClient.getContext(any())).thenAnswer(invocation -> {
            UUID target = invocation.getArgument(0);
            return relationships.getOrDefault(target, new RelationshipContext(false, false, false, false));
        });
        when(relationshipClient.listConnectedAuthorIds()).thenAnswer(invocation -> connectedAuthors);
    }

    @Test
    void publishFeedViewsExpiryAndAuthorizationWork() throws Exception {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        profiles.put(alice, new UserProfileInfo(alice, "Alice", "PUBLIC"));
        profiles.put(bob, new UserProfileInfo(bob, "Bob", "PUBLIC"));

        UUID pendingMedia = UUID.randomUUID();
        UUID foreignMedia = UUID.randomUUID();
        UUID readyMedia = UUID.randomUUID();
        mediaAssets.put(pendingMedia, media(pendingMedia, alice, "PENDING"));
        mediaAssets.put(foreignMedia, media(foreignMedia, bob, "READY"));
        mediaAssets.put(readyMedia, media(readyMedia, alice, "READY"));

        mockMvc.perform(post("/api/v1/stories")
                        .with(jwtUser(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"mediaId":"%s","audience":"FRIENDS"}
                                """.formatted(pendingMedia)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEDIA_NOT_READY"));

        mockMvc.perform(post("/api/v1/stories")
                        .with(jwtUser(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"mediaId":"%s","audience":"FRIENDS"}
                                """.formatted(foreignMedia)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MEDIA_NOT_OWNED"));

        MvcResult created = mockMvc.perform(post("/api/v1/stories")
                        .with(jwtUser(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"mediaId":"%s","caption":"Sunset","audience":"FRIENDS"}
                                """.formatted(readyMedia)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerDisplayName").value("Alice"))
                .andExpect(jsonPath("$.caption").value("Sunset"))
                .andReturn();
        UUID storyId = UUID.fromString(json(created).get("id").asString());
        assertThat(eventCount("StoryPublished", storyId)).isEqualTo(1);

        // Stranger cannot record view or see media visibility.
        mockMvc.perform(post("/api/v1/stories/{storyId}/views", storyId).with(jwtUser(stranger)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/internal/media/{mediaId}/visibility", readyMedia)
                        .param("viewerId", stranger.toString())
                        .with(jwtUser(stranger)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visible").value(false));

        // Friend Bob sees the story in feed and can record view idempotently.
        connectedAuthors = Set.of(alice);
        relationships.put(alice, new RelationshipContext(true, false, false, false));
        mockMvc.perform(get("/api/v1/stories/feed").with(jwtUser(bob)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(storyId.toString()))
                .andExpect(jsonPath("$.items[0].viewedByViewer").value(false));

        mockMvc.perform(get("/internal/media/{mediaId}/visibility", readyMedia)
                        .param("viewerId", bob.toString())
                        .with(jwtUser(bob)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visible").value(true));

        mockMvc.perform(post("/api/v1/stories/{storyId}/views", storyId).with(jwtUser(bob)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewCount").value(1));
        mockMvc.perform(post("/api/v1/stories/{storyId}/views", storyId).with(jwtUser(bob)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewCount").value(1));

        // Non-owner cannot delete visible story -> 403.
        mockMvc.perform(delete("/api/v1/stories/{storyId}", storyId).with(jwtUser(bob)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("STORY_NOT_OWNED"));

        // Expired story disappears from feed and cannot be viewed (SRS §14.2 #12).
        jdbcTemplate.update(
                "update story set expires_at = ? where id = ?",
                Timestamp.from(Instant.now().minusSeconds(5)),
                storyId);
        mockMvc.perform(get("/api/v1/stories/feed").with(jwtUser(bob)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(post("/api/v1/stories/{storyId}/views", storyId).with(jwtUser(bob)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/internal/media/{mediaId}/visibility", readyMedia)
                        .param("viewerId", bob.toString())
                        .with(jwtUser(bob)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visible").value(false));
    }

    private int eventCount(String eventType, UUID aggregateId) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from outbox_event where event_type = ? and aggregate_id = ?",
                Integer.class,
                eventType,
                aggregateId);
        return count == null ? 0 : count;
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private static MediaInfo media(UUID id, UUID ownerId, String status) {
        return new MediaInfo(
                id,
                ownerId,
                "image/png",
                128L,
                10,
                10,
                status,
                "READY".equals(status) ? "https://storage.test/" + id : null);
    }

    private static RequestPostProcessor jwtUser(UUID userId) {
        return jwt().jwt(jwt -> jwt.subject(userId.toString()).claim("username", "user-" + userId));
    }
}
