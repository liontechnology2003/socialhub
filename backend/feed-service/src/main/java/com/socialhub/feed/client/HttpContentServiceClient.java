package com.socialhub.feed.client;

import com.socialhub.platform.common.web.ApiException;
import jakarta.servlet.http.HttpServletRequest;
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
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.JsonNode;

@Component
public class HttpContentServiceClient implements ContentServiceClient {

    private final RestClient restClient;

    @Autowired
    public HttpContentServiceClient(
            @Value("${socialhub.clients.content-service-url:http://localhost:8085}") String baseUrl) {
        this(RestClient.builder().baseUrl(baseUrl).build());
    }

    HttpContentServiceClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public Optional<JsonNode> getAuthorizedPost(UUID postId) {
        try {
            RestClient.RequestHeadersSpec<?> spec =
                    restClient.get().uri("/api/v1/posts/{postId}", postId);
            String authorization = currentAuthorization();
            if (authorization != null) {
                spec = spec.header(HttpHeaders.AUTHORIZATION, authorization);
            }
            JsonNode body = spec.retrieve().body(JsonNode.class);
            if (body == null) {
                throw unavailable();
            }
            return Optional.of(body);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                return Optional.empty();
            }
            throw unavailable();
        } catch (RestClientException ex) {
            throw unavailable();
        }
    }

    private static String currentAuthorization() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest request = attrs.getRequest();
            String header = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (header != null && !header.isBlank()) {
                return header;
            }
        }
        return null;
    }

    private static ApiException unavailable() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "CONTENT_SERVICE_UNAVAILABLE",
                "Posts could not be verified. Please try again later.");
    }
}
