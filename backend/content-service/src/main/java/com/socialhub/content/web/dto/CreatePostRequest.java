package com.socialhub.content.web.dto;

import com.socialhub.content.domain.Audience;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record CreatePostRequest(
        String body, @NotNull(message = "must not be null") Audience audience, Boolean commentsEnabled, List<UUID> mediaIds) {}
