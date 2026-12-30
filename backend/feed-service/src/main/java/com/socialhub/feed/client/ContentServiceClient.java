package com.socialhub.feed.client;

import java.util.Optional;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

/** Retrieves and re-authorizes posts from Content Service on behalf of the current caller. */
public interface ContentServiceClient {

    Optional<JsonNode> getAuthorizedPost(UUID postId);
}
