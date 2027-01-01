package com.socialhub.media.client;

import com.socialhub.platform.common.web.ApiException;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Calls media-service internal endpoint to validate media for chat. */
@Component
public class HttpMessageMediaClient implements MessageMediaClient {

    private final RestClient restClient;

    @Autowired
    public HttpMessageMediaClient(
            @Value("${socialhub.clients.media-service-url:http://localhost:8084}") String baseUrl) {
        this(RestClient.builder().baseUrl(baseUrl).build());
    }

    HttpMessageMediaClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public boolean validateMediaForMessage(UUID mediaId, UUID ownerId) {
        try {
            var spec = restClient
                    .get()
                    .uri("/internal/media/{mediaId}/validate-for-message?ownerId={ownerId}", mediaId, ownerId);
            String authorization = CurrentBearerToken.get();
            if (authorization != null) {
                spec = spec.header(HttpHeaders.AUTHORIZATION, authorization);
            }
            MediaValidationResponse response = spec.retrieve().body(MediaValidationResponse.class);
            if (response == null) {
                throw unavailable();
            }
            return response.valid();
        } catch (RestClientException ex) {
            throw unavailable();
        }
    }

    private static ApiException unavailable() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "MEDIA_SERVICE_UNAVAILABLE",
                "Media validation could not be verified. Please try again later.");
    }

    private record MediaValidationResponse(boolean valid) {}
}