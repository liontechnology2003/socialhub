package com.socialhub.socialgraph;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.socialhub.socialgraph.client.AccountVisibility;
import com.socialhub.socialgraph.client.AccountVisibilityClient;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
    "spring.datasource.url=jdbc:h2:mem:socialgraph_api_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "socialhub.outbox.enabled=true",
    "socialhub.outbox.publisher-enabled=false",
    "spring.rabbitmq.listener.simple.auto-startup=false"
})
class SocialGraphApiTests {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AccountVisibilityClient accountVisibilityClient;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        when(accountVisibilityClient.getAccountVisibility(any())).thenReturn(AccountVisibility.PUBLIC);
    }

    @Test
    void friendRequestLifecycleAndOutboxEvents() throws Exception {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        RequestPostProcessor aliceJwt = jwtUser(alice);
        RequestPostProcessor bobJwt = jwtUser(bob);

        // Sending to yourself is rejected.
        mockMvc.perform(post("/api/v1/users/{userId}/friend-requests", alice).with(aliceJwt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SELF_ACTION_NOT_ALLOWED"));

        MvcResult created = mockMvc.perform(post("/api/v1/users/{userId}/friend-requests", bob).with(aliceJwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.senderId").value(alice.toString()))
                .andExpect(jsonPath("$.recipientId").value(bob.toString()))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        String requestId = json(created).get("id").asString();

        // A second pending request in either direction is a conflict.
        mockMvc.perform(post("/api/v1/users/{userId}/friend-requests", bob).with(aliceJwt))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FRIEND_REQUEST_ALREADY_PENDING"));
        mockMvc.perform(post("/api/v1/users/{userId}/friend-requests", alice).with(bobJwt))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FRIEND_REQUEST_ALREADY_PENDING"));

        mockMvc.perform(get("/api/v1/me/friend-requests").param("direction", "incoming").with(bobJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(requestId));

        // Only the recipient may accept.
        mockMvc.perform(post("/api/v1/friend-requests/{id}/accept", requestId).with(aliceJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/friend-requests/{id}/accept", requestId).with(bobJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(alice.toString()));

        // Request is no longer pending.
        mockMvc.perform(post("/api/v1/friend-requests/{id}/accept", requestId).with(bobJwt))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FRIEND_REQUEST_NOT_PENDING"));

        mockMvc.perform(get("/api/v1/me/friends").with(aliceJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].userId").value(bob.toString()));
        mockMvc.perform(get("/api/v1/me/friends").with(bobJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].userId").value(alice.toString()));

        // Already friends: another request is rejected.
        mockMvc.perform(post("/api/v1/users/{userId}/friend-requests", bob).with(aliceJwt))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_FRIENDS"));

        assertThat(eventCount("FriendRequestCreated", alice)).isEqualTo(1);
        assertThat(eventCount("FriendshipEstablished", alice)).isEqualTo(1);

        mockMvc.perform(delete("/api/v1/me/friends/{userId}", bob).with(aliceJwt))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/me/friends").with(aliceJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
        mockMvc.perform(delete("/api/v1/me/friends/{userId}", bob).with(aliceJwt))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FRIENDSHIP_NOT_FOUND"));
        assertThat(eventCount("FriendshipRemoved", alice)).isEqualTo(1);
    }

    @Test
    void rejectAndCancelFriendRequests() throws Exception {
        UUID sender = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        RequestPostProcessor senderJwt = jwtUser(sender);
        RequestPostProcessor recipientJwt = jwtUser(recipient);

        String firstId = json(mockMvc.perform(post("/api/v1/users/{userId}/friend-requests", recipient)
                                .with(senderJwt))
                        .andExpect(status().isCreated())
                        .andReturn())
                .get("id")
                .asString();

        // Only the sender may cancel.
        mockMvc.perform(delete("/api/v1/friend-requests/{id}", firstId).with(recipientJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/friend-requests/{id}", firstId).with(senderJwt))
                .andExpect(status().isNoContent());

        // After cancellation a new request for the same pair is allowed.
        String secondId = json(mockMvc.perform(post("/api/v1/users/{userId}/friend-requests", recipient)
                                .with(senderJwt))
                        .andExpect(status().isCreated())
                        .andReturn())
                .get("id")
                .asString();

        mockMvc.perform(post("/api/v1/friend-requests/{id}/reject", secondId).with(recipientJwt))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/me/friends").with(senderJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void publicAccountFollowIsImmediateAndUnfollowEmitsEvent() throws Exception {
        UUID follower = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        RequestPostProcessor followerJwt = jwtUser(follower);
        when(accountVisibilityClient.getAccountVisibility(target)).thenReturn(AccountVisibility.PUBLIC);

        mockMvc.perform(put("/api/v1/users/{userId}/follow", follower).with(followerJwt))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/users/{userId}/follow", target).with(jwtUser(target)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/users/{userId}/follow", target).with(followerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        // Idempotent repeat follow.
        mockMvc.perform(put("/api/v1/users/{userId}/follow", target).with(followerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(get("/api/v1/me/following").with(followerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].userId").value(target.toString()));
        mockMvc.perform(get("/api/v1/me/followers").with(jwtUser(target)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].userId").value(follower.toString()));
        assertThat(eventCount("FollowAccepted", follower)).isEqualTo(1);

        mockMvc.perform(delete("/api/v1/users/{userId}/follow", target).with(followerJwt))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/me/following").with(followerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
        assertThat(eventCount("FollowRemoved", follower)).isEqualTo(1);
    }

    @Test
    void privateAccountFollowRequiresApproval() throws Exception {
        UUID follower = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        RequestPostProcessor followerJwt = jwtUser(follower);
        RequestPostProcessor ownerJwt = jwtUser(owner);
        when(accountVisibilityClient.getAccountVisibility(owner)).thenReturn(AccountVisibility.PRIVATE);

        MvcResult followResult = mockMvc.perform(put("/api/v1/users/{userId}/follow", owner).with(followerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        String relationshipId = json(followResult).get("id").asString();

        // Pending follows do not appear as followers.
        mockMvc.perform(get("/api/v1/me/followers").with(ownerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());

        mockMvc.perform(get("/api/v1/me/follow-requests").with(ownerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(relationshipId))
                .andExpect(jsonPath("$.items[0].followerId").value(follower.toString()));

        mockMvc.perform(post("/api/v1/me/follow-requests/{id}/accept", relationshipId).with(followerJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/me/follow-requests/{id}/accept", relationshipId).with(ownerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        assertThat(eventCount("FollowAccepted", follower)).isEqualTo(1);

        mockMvc.perform(get("/api/v1/me/followers").with(ownerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].userId").value(follower.toString()));

        // A second private-follow request can be rejected.
        UUID otherFollower = UUID.randomUUID();
        MvcResult otherFollow = mockMvc.perform(put("/api/v1/users/{userId}/follow", owner)
                        .with(jwtUser(otherFollower)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        String otherRelationshipId = json(otherFollow).get("id").asString();
        mockMvc.perform(post("/api/v1/me/follow-requests/{id}/reject", otherRelationshipId).with(ownerJwt))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/me/follow-requests").with(ownerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void blockRemovesAllRelationshipsAndPreventsInteractions() throws Exception {
        UUID blocker = UUID.randomUUID();
        UUID blocked = UUID.randomUUID();
        RequestPostProcessor blockerJwt = jwtUser(blocker);
        RequestPostProcessor blockedJwt = jwtUser(blocked);

        // Establish friendship + mutual follows + pending request from a third user.
        String requestId = json(mockMvc.perform(post("/api/v1/users/{userId}/friend-requests", blocked)
                                .with(blockerJwt))
                        .andExpect(status().isCreated())
                        .andReturn())
                .get("id")
                .asString();
        mockMvc.perform(post("/api/v1/friend-requests/{id}/accept", requestId).with(blockedJwt))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/users/{userId}/follow", blocked).with(blockerJwt))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/users/{userId}/follow", blocker).with(blockedJwt))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/users/{userId}/block", blocker).with(blockerJwt))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/users/{userId}/block", blocked).with(blockerJwt))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/me/friends").with(blockerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
        mockMvc.perform(get("/api/v1/me/friends").with(blockedJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
        mockMvc.perform(get("/api/v1/me/followers").with(blockerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
        mockMvc.perform(get("/api/v1/me/following").with(blockerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
        mockMvc.perform(get("/api/v1/me/blocks").with(blockerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].userId").value(blocked.toString()));

        // New interactions are rejected while the block exists.
        mockMvc.perform(post("/api/v1/users/{userId}/friend-requests", blocked).with(blockerJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("USER_BLOCKED"));
        mockMvc.perform(put("/api/v1/users/{userId}/follow", blocked).with(blockerJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("USER_BLOCKED"));
        mockMvc.perform(post("/api/v1/users/{userId}/friend-requests", blocker).with(blockedJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("USER_BLOCKED"));

        assertThat(eventCount("UserBlocked", blocker)).isEqualTo(1);
        // FriendshipRemoved + two FollowRemoved (one per direction) events exist.
        assertThat(eventCount("FriendshipRemoved", blocker)).isGreaterThanOrEqualTo(1);
        assertThat(eventCount("FollowRemoved", blocker)).isGreaterThanOrEqualTo(1);

        // Blocking twice is idempotent.
        mockMvc.perform(put("/api/v1/users/{userId}/block", blocked).with(blockerJwt))
                .andExpect(status().isNoContent());
        assertThat(eventCount("UserBlocked", blocker)).isEqualTo(1);

        mockMvc.perform(delete("/api/v1/users/{userId}/block", blocked).with(blockerJwt))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/me/blocks").with(blockerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
        mockMvc.perform(put("/api/v1/users/{userId}/follow", blocked).with(blockerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        // Blocking cancels pending friend requests between the two users.
        UUID third = UUID.randomUUID();
        mockMvc.perform(post("/api/v1/users/{userId}/friend-requests", third).with(blockerJwt))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/v1/users/{userId}/block", third).with(blockerJwt))
                .andExpect(status().isNoContent());
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from friend_request where status = 'PENDING' and (sender_id in (?, ?) or recipient_id in (?, ?))",
                        Integer.class,
                        blocker,
                        third,
                        blocker,
                        third))
                .isZero();
    }

    @Test
    void relationshipContextReflectsFriendshipFollowAndBlocks() throws Exception {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        RequestPostProcessor aliceJwt = jwtUser(alice);
        RequestPostProcessor bobJwt = jwtUser(bob);

        // No relationship yet.
        mockMvc.perform(get("/internal/users/{userId}/relationship-context", bob).with(aliceJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.friend").value(false))
                .andExpect(jsonPath("$.following").value(false))
                .andExpect(jsonPath("$.followedBy").value(false))
                .andExpect(jsonPath("$.blocked").value(false));

        String requestId = json(mockMvc.perform(post("/api/v1/users/{userId}/friend-requests", bob)
                                .with(aliceJwt))
                        .andExpect(status().isCreated())
                        .andReturn())
                .get("id")
                .asString();
        mockMvc.perform(post("/api/v1/friend-requests/{id}/accept", requestId).with(bobJwt))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/users/{userId}/follow", bob).with(aliceJwt))
                .andExpect(status().isOk());

        mockMvc.perform(get("/internal/users/{userId}/relationship-context", bob).with(aliceJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.friend").value(true))
                .andExpect(jsonPath("$.following").value(true))
                .andExpect(jsonPath("$.followedBy").value(false))
                .andExpect(jsonPath("$.blocked").value(false));
        mockMvc.perform(get("/internal/users/{userId}/relationship-context", alice).with(bobJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.friend").value(true))
                .andExpect(jsonPath("$.following").value(false))
                .andExpect(jsonPath("$.followedBy").value(true));

        mockMvc.perform(put("/api/v1/users/{userId}/block", bob).with(aliceJwt))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/internal/users/{userId}/relationship-context", bob).with(aliceJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.friend").value(false))
                .andExpect(jsonPath("$.following").value(false))
                .andExpect(jsonPath("$.blocked").value(true));
        mockMvc.perform(get("/internal/users/{userId}/relationship-context", alice).with(bobJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blocked").value(true));

        mockMvc.perform(get("/internal/users/{userId}/relationship-context", bob))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        UUID user = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/me/friends"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(post("/api/v1/users/{userId}/friend-requests", user))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/v1/users/{userId}/follow", user))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/v1/users/{userId}/block", user))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/me/blocks"))
                .andExpect(status().isUnauthorized());
    }

    /** Counts outbox events of a type whose envelope mentions the given user (aggregate IDs vary by event). */
    private int eventCount(String eventType, UUID involvedUserId) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from outbox_event where event_type = ? and envelope like ?",
                Integer.class,
                eventType,
                "%" + involvedUserId + "%");
        return count == null ? 0 : count;
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private static RequestPostProcessor jwtUser(UUID userId) {
        return jwt().jwt(jwt -> jwt.subject(userId.toString()).claim("username", "user-" + userId));
    }
}
