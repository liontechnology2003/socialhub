package com.socialhub.profile.web.dto;

import com.socialhub.profile.domain.AccountVisibility;
import java.time.Instant;
import java.util.UUID;

public record PublicProfileResponse(
        UUID userId,
        String displayName,
        String bio,
        UUID avatarMediaId,
        UUID coverMediaId,
        AccountVisibility accountVisibility,
        boolean restricted,
        Boolean online,
        Instant lastSeenAt) {}