package com.socialhub.story.web.dto;

import com.socialhub.story.domain.Audience;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CreateStoryRequest(
        @NotNull(message = "must not be null") UUID mediaId,
        @Size(max = 500, message = "must be at most 500 characters") String caption,
        @NotNull(message = "must not be null") Audience audience) {}
