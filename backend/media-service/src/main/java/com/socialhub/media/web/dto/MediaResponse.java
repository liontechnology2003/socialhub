package com.socialhub.media.web.dto;

import com.socialhub.media.domain.MediaStatus;
import java.time.Instant;
import java.util.UUID;

public record MediaResponse(
        UUID id,
        UUID ownerId,
        String mimeType,
        Long sizeBytes,
        Integer width,
        Integer height,
        String checksum,
        MediaStatus status,
        Instant createdAt,
        String url) {}
