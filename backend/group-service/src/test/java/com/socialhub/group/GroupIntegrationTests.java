package com.socialhub.group;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.socialhub.group.domain.GroupVisibility;
import com.socialhub.group.domain.JoinRequestStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Integration tests for the full group lifecycle:
 * create → list → join request → approve → member → leave/delete.
 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:group_integration_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "socialhub.outbox.enabled=true",
    "socialhub.outbox.publisher-enabled=false"
})
class GroupIntegrationTests {

    private static final String OWNER_SUBJECT = "user-owner-11111111-1111-1111-1111-111111111111";
    private static final String MEMBER_SUBJECT = "user-member-22222222-2222-2222-2222-222222222222";
    private static final String ADMIN_SUBJECT = "user-admin-33333333-3333-3333-3333-333333333333";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    void createListGetUpdateDeleteGroupFlow() throws Exception {
        // Create a public group as owner.
        String createBody = """
                {"name":"Developers Guild","description":"A group for developers","visibility":"PUBLIC"}
                """;
        MvcResult createResult = mockMvc.perform(post("/api/v1/groups")
                        .with(jwt().jwt(builder -> builder
                                .subject(OWNER_SUBJECT)
                                .issuer("socialhub-auth")
                                .audience(Set.of("socialhub-api")))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode createJson = json(createResult);
        String groupId = createJson.get("id").asString();
        assertThat(createJson.get("name").asText()).isEqualTo("Developers Guild");
        assertThat(createJson.get("visibility").asText()).isEqualTo("PUBLIC");

        // List my groups — should include the created group.
        MvcResult listResult = mockMvc.perform(get("/api/v1/groups")
                        .with(jwt().jwt(builder -> builder
                                .subject(OWNER_SUBJECT)
                                .issuer("socialhub-auth")
                                .audience(Set.of("socialhub-api")))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode listJson = json(listResult);
        assertThat(listJson.isArray()).isTrue();
        boolean found = false;
        for (var node : listJson) {
            if (node.get("id").asText().equals(groupId)) {
                found = true;
                break;
            }
        }
        assertThat(found).isTrue();

        // Get the group.
        mockMvc.perform(get("/api/v1/groups/{groupId}", groupId)
                        .with(jwt().jwt(builder -> builder
                                .subject(OWNER_SUBJECT)
                                .issuer("socialhub-auth")
                                .audience(Set.of("socialhub-api")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(groupId));

        // Update the group.
        String updateBody = """
                {"name":"Dev Guild Updated","description":"Updated description","visibility":"PRIVATE"}
                """;
        mockMvc.perform(patch("/api/v1/groups/{groupId}", groupId)
                        .with(jwt().jwt(builder -> builder
                                .subject(OWNER_SUBJECT)
                                .issuer("socialhub-auth")
                                .audience(Set.of("socialhub-api"))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Dev Guild Updated"));

        // List members — owner should be the only member with OWNER role.
        MvcResult membersResult = mockMvc.perform(get("/api/v1/groups/{groupId}/members")
                        .with(jwt().jwt(builder -> builder
                                .subject(OWNER_SUBJECT)
                                .issuer("socialhub-auth")
                                .audience(Set.of("socialhub-api")))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode membersJson = json(membersResult);
        assertThat(membersJson.isArray()).isTrue();
        boolean memberFound = false;
        for (var node : membersJson) {
            if (node.get("userId").asText().equals(OWNER_SUBJECT)
                    && node.get("role").asText().equals("OWNER")) {
                memberFound = true;
                break;
            }
        }
        assertThat(memberFound).isTrue();

        // Delete the group.
        mockMvc.perform(delete("/api/v1/groups/{groupId}", groupId)
                        .with(jwt().jwt(builder -> builder
                                .subject(OWNER_SUBJECT)
                                .issuer("socialhub-auth")
                                .audience(Set.of("socialhub-api")))))
                .andExpect(status().isNoContent());

        // Verify deletion — group no longer visible.
        mockMvc.perform(get("/api/v1/groups/{groupId}", groupId)
                        .with(jwt().jwt(builder -> builder
                                .subject(OWNER_SUBJECT)
                                .issuer("socialhub-auth")
                                .audience(Set.of("socialhub-api")))))
                .andExpect(status().isNotFound());
    }

    @Test
    void joinRequestFlow() throws Exception {
        // Create a private group as owner.
        MvcResult createResult = mockMvc.perform(post("/api/v1/groups")
                        .with(jwt().jwt(builder -> builder
                                .subject(OWNER_SUBJECT)
                                .issuer("socialhub-auth")
                                .audience(Set.of("socialhub-api"))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Private Club\",\"description\":\"Private\",\"visibility\":\"PRIVATE\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String groupId = json(createResult).get("id").asString();

        // Member requests to join.
        MvcResult requestResult = mockMvc.perform(post("/api/v1/groups/{groupId}/join-requests", groupId)
                        .with(jwt().jwt(builder -> builder
                                .subject(MEMBER_SUBJECT)
                                .issuer("socialhub-auth")
                                .audience(Set.of("socialhub-api"))))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andReturn();
        String requestId = json(requestResult).get("id").asString();

        // List join requests as owner.
        MvcResult requestsResult = mockMvc.perform(get("/api/v1/groups/{groupId}/join-requests", groupId)
                        .with(jwt().jwt(builder -> builder
                                .subject(OWNER_SUBJECT)
                                .issuer("socialhub-auth")
                                .audience(Set.of("socialhub-api"))))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode requestsJson = json(requestsResult);
        assertThat(requestsJson.isArray()).isTrue();
        boolean requestFound = false;
        for (var node : requestsJson) {
            if (node.get("id").asText().equals(requestId)
                    && node.get("status").asText().equals("PENDING")) {
                requestFound = true;
                break;
            }
        }
        assertThat(requestFound).isTrue();

        // Approve the join request.
        mockMvc.perform(post("/api/v1/groups/{groupId}/join-requests/{requestId}/decide", groupId, requestId)
                        .with(jwt().jwt(builder -> builder
                                .subject(OWNER_SUBJECT)
                                .issuer("socialhub-auth")
                                .audience(Set.of("socialhub-api"))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // Member is now a member — can list members.
        mockMvc.perform(get("/api/v1/groups/{groupId}/members", groupId)
                        .with(jwt().jwt(builder -> builder
                                .subject(MEMBER_SUBJECT)
                                .issuer("socialhub-auth")
                                .audience(Set.of("socialhub-api")))))
                .andExpect(status().isOk());
    }

    @Test
    void nonOwnerCannotUpdateGroup() throws Exception {
        MvcResult createResult = mockMvc.perform(post("/api/v1/groups")
                        .with(jwt().jwt(builder -> builder
                                .subject(OWNER_SUBJECT)
                                .issuer("socialhub-auth")
                                .audience(Set.of("socialhub-api"))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Owned Group\",\"description\":\"desc\",\"visibility\":\"PUBLIC\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String groupId = json(createResult).get("id").asString();

        // Non-owner tries to update — should be forbidden.
        mockMvc.perform(patch("/api/v1/groups/{groupId}", groupId)
                        .with(jwt().jwt(builder -> builder
                                .subject(MEMBER_SUBJECT)
                                .issuer("socialhub-auth")
                                .audience(Set.of("socialhub-api"))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hacked\",\"description\":\"hacked\",\"visibility\":\"PUBLIC\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/groups"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/groups")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"visibility\":\"PUBLIC\"}"))
                .andExpect(status().isUnauthorized());
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder patch(
            String uriTemplate, Object... uriVariables) {
        return org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(uriTemplate, uriVariables);
    }
}
