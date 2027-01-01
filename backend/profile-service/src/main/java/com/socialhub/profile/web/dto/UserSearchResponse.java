package com.socialhub.profile.web.dto;

import com.socialhub.profile.domain.AccountVisibility;
import java.time.Instant;
import java.util.UUID;

/** Lightweight user summary for search results. */
public record UserSearchResponse(
        UUID userId,
        String displayName,
        String username,
        UUID avatarMediaId,
        AccountVisibility accountVisibility,
        boolean restricted,
        Boolean online,
        Instant lastSeenAt) {}