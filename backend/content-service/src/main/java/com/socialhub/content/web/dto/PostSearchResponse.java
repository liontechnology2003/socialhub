package com.socialhub.content.web.dto;

import com.socialhub.content.domain.Audience;
import com.socialhub.content.domain.PostStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Lightweight post summary for search results. */
public record PostSearchResponse(
        UUID id,
        UUID authorId,
        String authorDisplayName,
        UUID authorAvatarMediaId,
        String bodyPreview,
        List<PostMediaResponse> media,
        Audience audience,
        PostStatus status,
        int reactionCount,
        int commentCount,
        int shareCount,
        Instant createdAt) {}