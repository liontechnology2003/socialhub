package com.socialhub.messaging.client;

import com.socialhub.platform.common.web.ApiException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class HttpMessagingPolicyClient implements MessagingPolicyClient {

    private final RestClient restClient;

    @Autowired
    public HttpMessagingPolicyClient(
            @Value("${socialhub.clients.profile-service-url:http://localhost:8082}") String baseUrl) {
        this(RestClient.builder().baseUrl(baseUrl).build());
    }

    HttpMessagingPolicyClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public Optional<String> findMessagePermission(UUID userId) {
        try {
            RestClient.RequestHeadersSpec<?> spec = restClient
                    .get()
                    .uri("/internal/users/{userId}/messaging-policy", userId);
            String authorization = CurrentBearerToken.get();
            if (authorization != null) {
                spec = spec.header(HttpHeaders.AUTHORIZATION, authorization);
            }
            PolicyView policy = spec.retrieve().body(PolicyView.class);
            if (policy == null || policy.messagePermission() == null) {
                throw unavailable();
            }
            return Optional.of(policy.messagePermission());
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                return Optional.empty();
            }
            throw unavailable();
        } catch (RestClientException ex) {
            throw unavailable();
        }
    }

    private static ApiException unavailable() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "PROFILE_SERVICE_UNAVAILABLE",
                "Messaging permissions could not be verified. Please try again later.");
    }

    private record PolicyView(String messagePermission) {}
}
