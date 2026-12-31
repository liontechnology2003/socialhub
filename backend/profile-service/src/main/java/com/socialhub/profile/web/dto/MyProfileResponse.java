package com.socialhub.profile.web.dto;

import com.socialhub.profile.domain.AccountVisibility;
import com.socialhub.profile.domain.MessagePermission;
import java.time.Instant;
import java.util.UUID;

public record MyProfileResponse(
        UUID userId,
        String displayName,
        String bio,
        UUID avatarMediaId,
        UUID coverMediaId,
        AccountVisibility accountVisibility,
        MessagePermission messagePermission,
        boolean showActivity,
        Instant createdAt,
        Instant updatedAt,
        String username) {}
