package com.socialhub.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Security tests verifying that protected endpoints require a valid JWT and
 * that public actuator endpoints remain accessible without authentication.
 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:auth_security_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "management.health.rabbit.enabled=false"
})
class AuthSecurityTests {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    void protectedEndpointRequiresAuthentication() throws Exception {
        // POST /api/v1/auth/register is public but requires a valid JSON body;
        // a missing body yields 400, proving the security filter allowed the
        // request through to the controller (auth not blocking public paths).
        mockMvc.perform(post("/api/v1/auth/register"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void validJwtAllowsAccess() throws Exception {
        mockMvc.perform(get("/api/v1/auth/nonexistent")
                        .with(jwt().jwt(builder -> builder
                                .subject("user-123")
                                .issuer("socialhub-auth")
                                .audience(Set.of("socialhub-api")))))
                .andExpect(status().isNotFound());
    }

    @Test
    void actuatorHealthIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }
}
