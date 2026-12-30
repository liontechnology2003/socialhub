package com.socialhub.story.client;

import com.socialhub.platform.common.web.ApiException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class HttpRelationshipClient implements RelationshipClient {

    private final RestClient restClient;

    @Autowired
    public HttpRelationshipClient(
            @Value("${socialhub.clients.social-graph-service-url:http://localhost:8083}") String baseUrl) {
        this(RestClient.builder().baseUrl(baseUrl).build());
    }

    HttpRelationshipClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public RelationshipContext getContext(UUID targetUserId) {
        try {
            RestClient.RequestHeadersSpec<?> spec = restClient
                    .get()
                    .uri("/internal/users/{userId}/relationship-context", targetUserId);
            String authorization = CurrentBearerToken.get();
            if (authorization != null) {
                spec = spec.header(HttpHeaders.AUTHORIZATION, authorization);
            }
            RelationshipContext context = spec.retrieve().body(RelationshipContext.class);
            if (context == null) {
                throw unavailable();
            }
            return context;
        } catch (RestClientException ex) {
            throw unavailable();
        }
    }

    @Override
    public Set<UUID> listConnectedAuthorIds() {
        try {
            Set<UUID> ids = new LinkedHashSet<>();
            ConnectionList friends = getList("/api/v1/me/friends");
            if (friends != null && friends.items() != null) {
                friends.items().forEach(item -> ids.add(item.userId()));
            }
            ConnectionList following = getList("/api/v1/me/following");
            if (following != null && following.items() != null) {
                following.items().forEach(item -> ids.add(item.userId()));
            }
            return ids;
        } catch (RestClientException ex) {
            throw unavailable();
        }
    }

    private ConnectionList getList(String path) {
        RestClient.RequestHeadersSpec<?> spec = restClient.get().uri(path);
        String authorization = CurrentBearerToken.get();
        if (authorization != null) {
            spec = spec.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        return spec.retrieve().body(ConnectionList.class);
    }

    private static ApiException unavailable() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "SOCIAL_GRAPH_SERVICE_UNAVAILABLE",
                "Relationships could not be verified. Please try again later.");
    }

    private record ConnectionList(List<ConnectionItem> items) {}

    private record ConnectionItem(UUID userId) {}
}
