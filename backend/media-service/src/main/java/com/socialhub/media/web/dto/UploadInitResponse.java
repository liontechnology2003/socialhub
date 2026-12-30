package com.socialhub.media.web.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record UploadInitResponse(
        UUID uploadId,
        UUID mediaId,
        String uploadUrl,
        String method,
        Map<String, String> headers,
        Instant expiresAt) {}
