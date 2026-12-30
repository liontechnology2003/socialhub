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

/**
 * Calls Story Service's internal endpoint to check whether media attached to
 * an active story may be viewed by a given viewer. Fails closed when unavailable.
 */
@Component
public class StoryServiceClient implements StoryAccessClient {

    private final RestClient restClient;

    @Autowired
    public StoryServiceClient(
            @Value("${socialhub.clients.story-service-url:http://localhost:8087}") String baseUrl) {
        this(RestClient.builder().baseUrl(baseUrl).build());
    }

    StoryServiceClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public boolean canViewMedia(UUID mediaId, UUID viewerId) {
        try {
            RestClient.RequestHeadersSpec<?> spec = restClient
                    .get()
                    .uri(
                            "/internal/media/{mediaId}/visibility?viewerId={viewerId}",
                            mediaId,
                            viewerId);
            String authorization = CurrentBearerToken.get();
            if (authorization != null) {
                spec = spec.header(HttpHeaders.AUTHORIZATION, authorization);
            }
            MediaVisibilityResponse response = spec.retrieve().body(MediaVisibilityResponse.class);
            if (response == null) {
                throw unavailable();
            }
            return response.visible();
        } catch (RestClientException ex) {
            throw unavailable();
        }
    }

    private static ApiException unavailable() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "STORY_SERVICE_UNAVAILABLE",
                "Story media access could not be verified. Please try again later.");
    }

    private record MediaVisibilityResponse(boolean visible) {}
}
