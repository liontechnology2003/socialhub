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
public class HttpMediaServiceClient implements MediaServiceClient {

    private final RestClient restClient;

    @Autowired
    public HttpMediaServiceClient(
            @Value("${socialhub.clients.media-service-url:http://localhost:8084}") String baseUrl) {
        this(RestClient.builder().baseUrl(baseUrl).build());
    }

    HttpMediaServiceClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public MediaInfo getMedia(UUID mediaId) {
        try {
            RestClient.RequestHeadersSpec<?> spec =
                    restClient.get().uri("/api/v1/media/{mediaId}", mediaId);
            String authorization = CurrentBearerToken.get();
            if (authorization != null) {
                spec = spec.header(HttpHeaders.AUTHORIZATION, authorization);
            }
            MediaInfo info = spec.retrieve().body(MediaInfo.class);
            if (info == null) {
                throw unavailable();
            }
            return info;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new ApiException(
                        HttpStatus.NOT_FOUND, "MEDIA_NOT_FOUND", "The referenced media does not exist.");
            }
            throw unavailable();
        } catch (RestClientException ex) {
            throw unavailable();
        }
    }

    private static ApiException unavailable() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "MEDIA_SERVICE_UNAVAILABLE",
                "Media could not be verified. Please try again later.");
    }
}
