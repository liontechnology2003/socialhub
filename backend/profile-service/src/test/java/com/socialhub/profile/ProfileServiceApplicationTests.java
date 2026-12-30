package com.socialhub.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.socialhub.profile.messaging.UserRegisteredListener;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:profile_p2_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "socialhub.outbox.enabled=true",
    "socialhub.outbox.publisher-enabled=false",
    "spring.rabbitmq.listener.simple.auto-startup=false"
})
class ProfileServiceApplicationTests {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserRegisteredListener userRegisteredListener;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void profileUpdateAndPrivacyRulesAreEnforced() throws Exception {
        UUID alice = UUID.randomUUID();
        RequestPostProcessor aliceJwt = jwtUser(alice, "alice");

        mockMvc.perform(patch("/api/v1/me/profile")
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Alice Updated\",\"bio\":\"Hello SocialHub\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(alice.toString()))
                .andExpect(jsonPath("$.displayName").value("Alice Updated"))
                .andExpect(jsonPath("$.bio").value("Hello SocialHub"))
                .andExpect(jsonPath("$.accountVisibility").value("PUBLIC"));

        mockMvc.perform(get("/api/v1/users/{userId}", alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Alice Updated"))
                .andExpect(jsonPath("$.bio").value("Hello SocialHub"))
                .andExpect(jsonPath("$.accountVisibility").value("PUBLIC"))
                .andExpect(jsonPath("$.restricted").value(false));

        mockMvc.perform(patch("/api/v1/me/privacy")
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accountVisibility":"PRIVATE","messagePermission":"FOLLOWERS","showActivity":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountVisibility").value("PRIVATE"))
                .andExpect(jsonPath("$.messagePermission").value("FOLLOWERS"))
                .andExpect(jsonPath("$.showActivity").value(false));

        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from outbox_event where event_type = 'ProfilePrivacyChanged' and aggregate_id = ?",
                        Integer.class,
                        alice))
                .isEqualTo(1);

        // Repeating the same visibility must not emit another event.
        mockMvc.perform(patch("/api/v1/me/privacy")
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountVisibility\":\"PRIVATE\"}"))
                .andExpect(status().isOk());
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from outbox_event where event_type = 'ProfilePrivacyChanged' and aggregate_id = ?",
                        Integer.class,
                        alice))
                .isEqualTo(1);

        // Unauthorized visitor only sees the display name on a private profile.
        mockMvc.perform(get("/api/v1/users/{userId}", alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Alice Updated"))
                .andExpect(jsonPath("$.bio").doesNotExist())
                .andExpect(jsonPath("$.restricted").value(true))
                .andExpect(jsonPath("$.accountVisibility").value("PRIVATE"));

        // Owner still sees their full profile.
        mockMvc.perform(get("/api/v1/users/{userId}", alice).with(aliceJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bio").value("Hello SocialHub"))
                .andExpect(jsonPath("$.restricted").value(false));

        mockMvc.perform(patch("/api/v1/me/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"No Auth\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(patch("/api/v1/me/privacy")
                        .with(aliceJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void userRegisteredListenerCreatesProfileIdempotently() throws Exception {
        UUID carol = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        String envelope = envelope(eventId, carol, "carol");

        userRegisteredListener.onUserRegistered(envelope);
        userRegisteredListener.onUserRegistered(envelope);

        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from user_profile where user_id = ?", Integer.class, carol))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from processed_event where event_id = ?", Integer.class, eventId))
                .isEqualTo(1);

        mockMvc.perform(get("/api/v1/users/{userId}", carol))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("carol"))
                .andExpect(jsonPath("$.restricted").value(false));

        // A different event ID for the same user is recorded but does not duplicate the profile.
        userRegisteredListener.onUserRegistered(envelope(UUID.randomUUID(), carol, "carol"));
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from user_profile where user_id = ?", Integer.class, carol))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from processed_event", Integer.class))
                .isGreaterThanOrEqualTo(2);
    }

    private static RequestPostProcessor jwtUser(UUID userId, String username) {
        return jwt().jwt(jwt -> jwt.subject(userId.toString()).claim("username", username));
    }

    private static String envelope(UUID eventId, UUID userId, String username) {
        return """
                {
                  "eventId":"%s",
                  "eventType":"UserRegistered",
                  "schemaVersion":1,
                  "producer":"auth-service",
                  "aggregateId":"%s",
                  "occurredAt":"2026-01-01T00:00:00Z",
                  "correlationId":"test-correlation",
                  "payload":{"userId":"%s","email":"%s@example.com","username":"%s"}
                }
                """.formatted(eventId, userId, userId, username, username);
    }
}
