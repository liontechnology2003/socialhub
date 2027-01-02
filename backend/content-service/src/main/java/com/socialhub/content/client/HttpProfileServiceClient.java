package com.socialhub.content.client;

import com.socialhub.platform.common.web.ApiException;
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
public class HttpProfileServiceClient implements ProfileServiceClient {

    private final RestClient restClient;

    @Autowired
    public HttpProfileServiceClient(
            @Value("${socialhub.clients.profile-service-url:http://localhost:8082}") String baseUrl) {
        this(RestClient.builder().baseUrl(baseUrl).build());
    }

    HttpProfileServiceClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public UserProfileInfo getUser(UUID userId) {
        try {
            RestClient.RequestHeadersSpec<?> spec =
                    restClient.get().uri("/api/v1/users/{userId}", userId);
            String authorization = CurrentBearerToken.get();
            if (authorization != null) {
                spec = spec.header(HttpHeaders.AUTHORIZATION, authorization);
            }
            UserProfileView profile = spec.retrieve().body(UserProfileView.class);
            if (profile == null || profile.userId() == null || profile.accountVisibility() == null) {
                throw unavailable();
            }
            return new UserProfileInfo(
                    profile.userId(), profile.displayName(), profile.accountVisibility(), profile.avatarMediaId());
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new ApiException(
                        HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "The requested user does not exist.");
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
                "Account privacy could not be verified. Please try again later.");
    }

    private record UserProfileView(
            UUID userId,
            String displayName,
            String accountVisibility,
            boolean restricted,
            UUID avatarMediaId) {}
}
