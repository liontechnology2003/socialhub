package com.socialhub.content.web.dto;

import java.time.Instant;
import java.util.UUID;

public record ShareResponse(
        UUID id, UUID originalPostId, UUID userId, String message, Instant createdAt) {}
