package com.socialhub.messaging.client;

import com.socialhub.platform.common.web.ApiException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Calls Profile Service internal endpoint to update user presence. */
@Component
public class HttpPresenceClient implements PresenceClient {

    private static final Logger log = LoggerFactory.getLogger(HttpPresenceClient.class);

    private final RestClient restClient;

    @Autowired
    public HttpPresenceClient(
            @Value("${socialhub.clients.profile-service-url:http://localhost:8082}") String baseUrl) {
        this(RestClient.builder().baseUrl(baseUrl).build());
    }

    HttpPresenceClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public void setOnline(UUID userId, boolean online) {
        try {
            var spec = restClient
                    .post()
                    .uri("/internal/users/{userId}/presence", userId)
                    .body(new PresenceUpdateRequest(userId, online));
            String authorization = CurrentBearerToken.get();
            if (authorization != null) {
                spec = spec.header(HttpHeaders.AUTHORIZATION, authorization);
            }
            spec.retrieve().toBodilessEntity();
            log.debug("Updated presence for user {} to online={}", userId, online);
        } catch (RestClientException ex) {
            // Fail silently - presence is best-effort and must not break messaging
            log.warn("Failed to update presence for user {}: {}", userId, ex.getMessage());
        }
    }

    private record PresenceUpdateRequest(UUID userId, boolean online) {}
}