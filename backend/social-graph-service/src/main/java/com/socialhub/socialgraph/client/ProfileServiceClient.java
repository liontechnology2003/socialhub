package com.socialhub.socialgraph.client;

import com.socialhub.platform.common.web.ApiException;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class ProfileServiceClient implements AccountVisibilityClient {

    private final RestClient restClient;

    @Autowired
    public ProfileServiceClient(
            @Value("${socialhub.clients.profile-service-url:http://localhost:8082}") String baseUrl) {
        this(RestClient.builder().baseUrl(baseUrl).build());
    }

    ProfileServiceClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public AccountVisibility getAccountVisibility(UUID userId) {
        try {
            ProfileView profile = restClient
                    .get()
                    .uri("/api/v1/users/{userId}", userId)
                    .retrieve()
                    .body(ProfileView.class);
            if (profile == null || profile.accountVisibility() == null) {
                throw unavailable();
            }
            return AccountVisibility.valueOf(profile.accountVisibility());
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

    private record ProfileView(
            UUID userId,
            String displayName,
            String bio,
            UUID avatarMediaId,
            UUID coverMediaId,
            String accountVisibility,
            boolean restricted) {}
}
