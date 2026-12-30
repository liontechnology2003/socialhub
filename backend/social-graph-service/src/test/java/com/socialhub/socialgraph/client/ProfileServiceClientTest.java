package com.socialhub.socialgraph.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.socialhub.platform.common.web.ApiException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ProfileServiceClientTest {

    private MockRestServiceServer server;
    private ProfileServiceClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://profile-service:8082");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new ProfileServiceClient(builder.build());
    }

    @Test
    void readsAccountVisibility() {
        UUID userId = UUID.randomUUID();
        server.expect(requestTo("http://profile-service:8082/api/v1/users/" + userId))
                .andRespond(withSuccess(
                        """
                        {"userId":"%s","displayName":"Alice","bio":null,"avatarMediaId":null,"coverMediaId":null,"accountVisibility":"PRIVATE","restricted":true}
                        """.formatted(userId),
                        MediaType.APPLICATION_JSON));

        assertThat(client.getAccountVisibility(userId)).isEqualTo(AccountVisibility.PRIVATE);
        server.verify();
    }

    @Test
    void missingUserMapsToNotFound() {
        UUID userId = UUID.randomUUID();
        server.expect(requestTo("http://profile-service:8082/api/v1/users/" + userId))
                .andRespond(withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON).body("{}"));

        assertThatThrownBy(() -> client.getAccountVisibility(userId))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(api.getCode()).isEqualTo("USER_NOT_FOUND");
                });
    }

    @Test
    void serverErrorFailsClosedAsUnavailable() {
        UUID userId = UUID.randomUUID();
        server.expect(requestTo("http://profile-service:8082/api/v1/users/" + userId))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> client.getAccountVisibility(userId))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(api.getCode()).isEqualTo("PROFILE_SERVICE_UNAVAILABLE");
                });
    }
}
