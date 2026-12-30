package com.socialhub.notification.client;

import com.socialhub.platform.common.web.ApiException;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class HttpProfileServiceClient implements ProfileServiceClient {

    private final RestClient restClient;

    public HttpProfileServiceClient(
            @Value("${socialhub.clients.profile-service-url:http://localhost:8082}") String baseUrl) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    @Override
    public String getDisplayName(UUID userId) {
        try {
            var spec = restClient.get().uri("/api/v1/users/{userId}", userId);
            String authorization = CurrentBearerToken.get();
            if (authorization != null) {
                spec = spec.header(HttpHeaders.AUTHORIZATION, authorization);
            }
            // The profile service returns a JSON object with a "displayName" field.
            // We use a simple Map to avoid coupling to the profile-service DTO.
            java.util.Map<String, Object> body = spec.retrieve().body(java.util.Map.class);
            if (body == null) {
                throw new ApiException(
                        HttpStatus.NOT_FOUND, "PROFILE_NOT_FOUND", "Profile not found for user: " + userId);
            }
            Object name = body.get("displayName");
            return name != null ? name.toString() : "user-" + userId;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new ApiException(
                        HttpStatus.NOT_FOUND, "PROFILE_NOT_FOUND", "Profile not found for user: " + userId);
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
                "Profile service could not be reached. Please try again later.");
    }
}
