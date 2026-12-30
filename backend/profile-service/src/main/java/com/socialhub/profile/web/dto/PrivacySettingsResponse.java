package com.socialhub.profile.web.dto;

import com.socialhub.profile.domain.AccountVisibility;
import com.socialhub.profile.domain.MessagePermission;
import java.time.Instant;

public record PrivacySettingsResponse(
        AccountVisibility accountVisibility,
        MessagePermission messagePermission,
        boolean showActivity,
        Instant updatedAt) {}
