package com.socialhub.content.web.dto;

import com.socialhub.content.domain.Audience;
import com.socialhub.content.domain.PostStatus;
import com.socialhub.content.domain.ReactionType;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record PostResponse(
        UUID id,
        UUID authorId,
        AuthorResponse author,
        String body,
        Audience audience,
        PostStatus status,
        boolean commentsEnabled,
        List<PostMediaResponse> media,
        Map<String, Long> reactionCounts,
        long reactionCount,
        long commentCount,
        long shareCount,
        ReactionType viewerReaction,
        boolean viewerIsAuthor,
        List<CommentResponse> comments,
        Instant createdAt,
        Instant updatedAt) {}
