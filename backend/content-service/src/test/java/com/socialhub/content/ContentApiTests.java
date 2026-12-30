package com.socialhub.content;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.socialhub.content.client.MediaServiceClient;
import com.socialhub.content.client.MediaServiceClient.MediaInfo;
import com.socialhub.content.client.ProfileServiceClient;
import com.socialhub.content.client.ProfileServiceClient.UserProfileInfo;
import com.socialhub.content.client.RelationshipClient;
import com.socialhub.content.client.RelationshipClient.RelationshipContext;
import com.socialhub.platform.common.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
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
    "spring.datasource.url=jdbc:h2:mem:content_api_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "socialhub.outbox.enabled=true",
    "socialhub.outbox.publisher-enabled=false",
    "spring.rabbitmq.listener.simple.auto-startup=false",
    "socialhub.content.max-media-per-post=2"
})
class ContentApiTests {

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

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        profiles.clear();
        mediaAssets.clear();
        relationships.clear();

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
    }

    @Test
    void mediaOwnershipAndReadyStateAreEnforced() throws Exception {
        UUID author = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        profiles.put(author, new UserProfileInfo(author, "Alice", "PUBLIC"));

        UUID pendingMedia = UUID.randomUUID();
        UUID foreignMedia = UUID.randomUUID();
        UUID readyMedia1 = UUID.randomUUID();
        UUID readyMedia2 = UUID.randomUUID();
        UUID readyMedia3 = UUID.randomUUID();

        mediaAssets.put(pendingMedia, media(pendingMedia, author, "PENDING"));
        mediaAssets.put(foreignMedia, media(foreignMedia, other, "READY"));
        mediaAssets.put(readyMedia1, media(readyMedia1, author, "READY"));
        mediaAssets.put(readyMedia2, media(readyMedia2, author, "READY"));
        mediaAssets.put(readyMedia3, media(readyMedia3, author, "READY"));

        mockMvc.perform(post("/api/v1/posts")
                        .with(jwtUser(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"pending","audience":"PUBLIC","mediaIds":["%s"]}
                                """.formatted(pendingMedia)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEDIA_NOT_READY"));

        mockMvc.perform(post("/api/v1/posts")
                        .with(jwtUser(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"foreign","audience":"PUBLIC","mediaIds":["%s"]}
                                """.formatted(foreignMedia)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MEDIA_NOT_OWNED"));

        mockMvc.perform(post("/api/v1/posts")
                        .with(jwtUser(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"missing","audience":"PUBLIC","mediaIds":["%s"]}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEDIA_NOT_FOUND"));

        mockMvc.perform(post("/api/v1/posts")
                        .with(jwtUser(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"too many","audience":"PUBLIC","mediaIds":["%s","%s","%s"]}
                                """.formatted(readyMedia1, readyMedia2, readyMedia3)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/posts")
                        .with(jwtUser(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"duplicate","audience":"PUBLIC","mediaIds":["%s","%s"]}
                                """.formatted(readyMedia1, readyMedia1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/posts")
                        .with(jwtUser(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"   ","audience":"PUBLIC"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        MvcResult created = mockMvc.perform(post("/api/v1/posts")
                        .with(jwtUser(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"Photo post","audience":"FRIENDS","mediaIds":["%s"]}
                                """.formatted(readyMedia1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.author.displayName").value("Alice"))
                .andExpect(jsonPath("$.media[0].id").value(readyMedia1.toString()))
                .andExpect(jsonPath("$.media[0].url").value("https://storage.test/" + readyMedia1))
                .andReturn();
        UUID postId = UUID.fromString(json(created).get("id").asString());
        assertThat(eventCount("PostPublished", postId)).isEqualTo(1);
    }

    @Test
    void enforcesAllAudiencesForPublicAndPrivateAccountsAndBlocks() throws Exception {
        UUID author = UUID.randomUUID();
        UUID viewer = UUID.randomUUID();
        profiles.put(author, new UserProfileInfo(author, "Alice", "PUBLIC"));

        UUID publicPost = createPost(author, "PUBLIC");
        UUID friendsPost = createPost(author, "FRIENDS");
        UUID followersPost = createPost(author, "FOLLOWERS");
        UUID onlyMePost = createPost(author, "ONLY_ME");

        // Stranger on PUBLIC account: only PUBLIC visible.
        relationships.put(author, new RelationshipContext(false, false, false, false));
        assertVisible(viewer, publicPost, true);
        assertVisible(viewer, friendsPost, false);
        assertVisible(viewer, followersPost, false);
        assertVisible(viewer, onlyMePost, false);

        // Follower-only on PUBLIC account: PUBLIC + FOLLOWERS visible.
        relationships.put(author, new RelationshipContext(false, true, false, false));
        assertVisible(viewer, publicPost, true);
        assertVisible(viewer, friendsPost, false);
        assertVisible(viewer, followersPost, true);
        assertVisible(viewer, onlyMePost, false);

        // Friend-only on PUBLIC account: PUBLIC + FRIENDS visible.
        relationships.put(author, new RelationshipContext(true, false, false, false));
        assertVisible(viewer, publicPost, true);
        assertVisible(viewer, friendsPost, true);
        assertVisible(viewer, followersPost, false);
        assertVisible(viewer, onlyMePost, false);

        // PRIVATE account: stranger sees nothing, even PUBLIC posts.
        profiles.put(author, new UserProfileInfo(author, "Alice", "PRIVATE"));
        relationships.put(author, new RelationshipContext(false, false, false, false));
        assertVisible(viewer, publicPost, false);
        assertVisible(viewer, friendsPost, false);
        assertVisible(viewer, followersPost, false);
        assertVisible(viewer, onlyMePost, false);

        // PRIVATE account + follower: PUBLIC and FOLLOWERS visible.
        relationships.put(author, new RelationshipContext(false, true, false, false));
        assertVisible(viewer, publicPost, true);
        assertVisible(viewer, friendsPost, false);
        assertVisible(viewer, followersPost, true);
        assertVisible(viewer, onlyMePost, false);

        // PRIVATE account + friend: PUBLIC and FRIENDS visible.
        relationships.put(author, new RelationshipContext(true, false, false, false));
        assertVisible(viewer, publicPost, true);
        assertVisible(viewer, friendsPost, true);
        assertVisible(viewer, followersPost, false);
        assertVisible(viewer, onlyMePost, false);

        // Block overrides all relationships.
        relationships.put(author, new RelationshipContext(true, true, true, true));
        assertVisible(viewer, publicPost, false);
        assertVisible(viewer, friendsPost, false);
        assertVisible(viewer, followersPost, false);
        assertVisible(viewer, onlyMePost, false);

        // Owner sees ONLY_ME even on PRIVATE account.
        assertVisible(author, onlyMePost, true);
    }

    @Test
    void reactionsCommentsSharesReportsAndOwnershipWork() throws Exception {
        UUID author = UUID.randomUUID();
        UUID friend = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        profiles.put(author, new UserProfileInfo(author, "Alice", "PUBLIC"));
        UUID readyMedia = UUID.randomUUID();
        mediaAssets.put(readyMedia, media(readyMedia, author, "READY"));

        MvcResult created = mockMvc.perform(post("/api/v1/posts")
                        .with(jwtUser(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"Initial","audience":"FRIENDS","mediaIds":["%s"]}
                                """.formatted(readyMedia)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID postId = UUID.fromString(json(created).get("id").asString());

        // Stranger cannot see, react, comment, share or report hidden post.
        relationships.put(author, new RelationshipContext(false, false, false, false));
        mockMvc.perform(put("/api/v1/posts/{postId}/reactions/me", postId)
                        .with(jwtUser(stranger))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"LIKE"}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/posts/{postId}/comments", postId)
                        .with(jwtUser(stranger))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"sneaky"}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/posts/{postId}/shares", postId)
                        .with(jwtUser(stranger))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"reshare"}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/internal/media/{mediaId}/visibility", readyMedia)
                        .param("viewerId", stranger.toString())
                        .with(jwtUser(stranger)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visible").value(false));

        // Friend can view, react (unique + update), comment, share, and report.
        relationships.put(author, new RelationshipContext(true, false, false, false));
        mockMvc.perform(get("/internal/media/{mediaId}/visibility", readyMedia)
                        .param("viewerId", friend.toString())
                        .with(jwtUser(friend)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visible").value(true));

        // Non-owner trying to edit/delete visible post gets 403.
        mockMvc.perform(patch("/api/v1/posts/{postId}", postId)
                        .with(jwtUser(friend))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"hijack"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("POST_NOT_OWNED"));

        mockMvc.perform(put("/api/v1/posts/{postId}/reactions/me", postId)
                        .with(jwtUser(friend))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"LIKE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reactionCount").value(1))
                .andExpect(jsonPath("$.reactionCounts.LIKE").value(1));
        mockMvc.perform(put("/api/v1/posts/{postId}/reactions/me", postId)
                        .with(jwtUser(friend))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"LOVE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reactionCount").value(1))
                .andExpect(jsonPath("$.reactionCounts.LIKE").value(0))
                .andExpect(jsonPath("$.reactionCounts.LOVE").value(1));
        assertThat(eventCount("PostLiked", postId)).isEqualTo(2);

        MvcResult commentRes = mockMvc.perform(post("/api/v1/posts/{postId}/comments", postId)
                        .with(jwtUser(friend))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"Great photo!"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.body").value("Great photo!"))
                .andReturn();
        UUID commentId = UUID.fromString(json(commentRes).get("id").asString());
        assertThat(eventCount("CommentCreated", commentId)).isEqualTo(1);

        // Author cannot edit friend's comment; friend can edit it.
        mockMvc.perform(patch("/api/v1/comments/{commentId}", commentId)
                        .with(jwtUser(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"edited by other"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMENT_NOT_OWNED"));

        mockMvc.perform(patch("/api/v1/comments/{commentId}", commentId)
                        .with(jwtUser(friend))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"Updated comment"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.edited").value(true));

        mockMvc.perform(post("/api/v1/posts/{postId}/shares", postId)
                        .with(jwtUser(friend))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"Sharing with friends"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.originalPostId").value(postId.toString()));

        mockMvc.perform(post("/api/v1/reports")
                        .with(jwtUser(friend))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"resourceType":"POST","resourceId":"%s","reason":"Spam content check"}
                                """.formatted(postId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"));

        // Author disables comments -> new comments fail with 403 COMMENTS_DISABLED.
        mockMvc.perform(patch("/api/v1/posts/{postId}", postId)
                        .with(jwtUser(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"Updated post","commentsEnabled":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commentsEnabled").value(false));
        assertThat(eventCount("PostUpdated", postId)).isEqualTo(1);

        mockMvc.perform(post("/api/v1/posts/{postId}/comments", postId)
                        .with(jwtUser(friend))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"Blocked comment"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMENTS_DISABLED"));

        // Author deletes post -> PostDeleted emitted, post becomes 404.
        mockMvc.perform(delete("/api/v1/posts/{postId}", postId).with(jwtUser(author)))
                .andExpect(status().isNoContent());
        assertThat(eventCount("PostDeleted", postId)).isEqualTo(1);
        mockMvc.perform(get("/api/v1/posts/{postId}", postId).with(jwtUser(author)))
                .andExpect(status().isNotFound());
    }

    @Test
    void cursorPaginationFiltersByVisibilityAndFailsClosedOnDependencyError() throws Exception {
        UUID author = UUID.randomUUID();
        UUID viewer = UUID.randomUUID();
        profiles.put(author, new UserProfileInfo(author, "Alice", "PUBLIC"));
        relationships.put(author, new RelationshipContext(false, false, false, false));

        createPost(author, "PUBLIC");
        createPost(author, "ONLY_ME");
        createPost(author, "PUBLIC");

        MvcResult page1 = mockMvc.perform(get("/api/v1/posts")
                        .param("authorId", author.toString())
                        .param("limit", "2")
                        .with(jwtUser(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasMore").value(true))
                .andReturn();
        String cursor = json(page1).get("nextCursor").asString();
        assertThat(json(page1).get("items").size()).isEqualTo(1);

        MvcResult page2 = mockMvc.perform(get("/api/v1/posts")
                        .param("authorId", author.toString())
                        .param("limit", "2")
                        .param("cursor", cursor)
                        .with(jwtUser(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasMore").value(false))
                .andReturn();
        assertThat(json(page2).get("items").size()).isEqualTo(1);

        // Fail closed when social graph service is unavailable.
        UUID postId = createPost(author, "PUBLIC");
        when(relationshipClient.getContext(author))
                .thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SOCIAL_GRAPH_SERVICE_UNAVAILABLE", "Down"));
        mockMvc.perform(get("/api/v1/posts/{postId}", postId).with(jwtUser(viewer)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SOCIAL_GRAPH_SERVICE_UNAVAILABLE"));
    }

    private UUID createPost(UUID author, String audience) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/posts")
                        .with(jwtUser(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"Post %s","audience":"%s"}
                                """.formatted(audience, audience)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(json(result).get("id").asString());
    }

    private void assertVisible(UUID viewer, UUID postId, boolean expected) throws Exception {
        mockMvc.perform(get("/api/v1/posts/{postId}", postId).with(jwtUser(viewer)))
                .andExpect(expected ? status().isOk() : status().isNotFound());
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
