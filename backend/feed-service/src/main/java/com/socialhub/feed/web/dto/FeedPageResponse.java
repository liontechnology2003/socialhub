package com.socialhub.feed.web.dto;

import java.util.List;
import tools.jackson.databind.JsonNode;

public record FeedPageResponse(List<JsonNode> items, String nextCursor, boolean hasMore) {}
