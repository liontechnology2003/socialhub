package com.socialhub.media.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateUploadRequest(
        @NotBlank(message = "must not be blank") String contentType,
        @NotNull(message = "must not be null") @Positive(message = "must be positive") Long sizeBytes) {}
