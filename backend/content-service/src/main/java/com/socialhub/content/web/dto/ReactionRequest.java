package com.socialhub.content.web.dto;

import com.socialhub.content.domain.ReactionType;
import jakarta.validation.constraints.NotNull;

public record ReactionRequest(@NotNull(message = "must not be null") ReactionType type) {}
