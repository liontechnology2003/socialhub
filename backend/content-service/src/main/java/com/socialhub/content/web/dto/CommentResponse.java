package com.socialhub.content.web.dto;

import java.time.Instant;
import java.util.UUID;

public record CommentResponse(
        UUID id,
        UUID postId,
        UUID authorId,
        UUID parentCommentId,
        String body,
        Instant createdAt,
        Instant updatedAt,
        boolean edited,
        boolean viewerIsAuthor) {}
