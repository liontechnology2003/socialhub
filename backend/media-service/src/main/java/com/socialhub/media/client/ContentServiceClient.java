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
 * Calls Content Service's internal endpoint to decide whether media attached to
 * a post may be viewed by a given viewer. Fails closed when unavailable.
 */
@Component
public class ContentServiceClient implements ContentAccessClient {

    private final RestClient restClient;

    @Autowired
    public ContentServiceClient(
            @Value("${socialhub.clients.content-service-url:http://localhost:8085}") String baseUrl) {
        this(RestClient.builder().baseUrl(baseUrl).build());
    }

    ContentServiceClient(RestClient restClient) {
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
                "CONTENT_SERVICE_UNAVAILABLE",
                "Media access could not be verified. Please try again later.");
    }

    private record MediaVisibilityResponse(boolean visible) {}
}
