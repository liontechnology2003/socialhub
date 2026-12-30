package com.socialhub.story.web.dto;

import com.socialhub.story.domain.Audience;
import java.time.Instant;
import java.util.UUID;

public record StoryResponse(
        UUID id,
        UUID ownerId,
        String ownerDisplayName,
        UUID mediaId,
        String mediaUrl,
        String caption,
        Audience audience,
        boolean viewedByViewer,
        long viewCount,
        boolean viewerIsOwner,
        Instant createdAt,
        Instant expiresAt) {}
