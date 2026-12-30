package com.socialhub.content.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CreateCommentRequest(
        @NotBlank(message = "must not be blank")
                @Size(max = 1000, message = "must be at most 1000 characters")
                String body,
        UUID parentCommentId) {}
