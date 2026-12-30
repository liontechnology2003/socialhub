package com.socialhub.content.web.dto;

import com.socialhub.content.domain.ReactionType;
import java.util.Map;
import java.util.UUID;

public record ReactionResponse(
        UUID postId, UUID userId, ReactionType type, Map<String, Long> reactionCounts, long reactionCount) {}
