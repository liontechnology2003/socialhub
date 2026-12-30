package com.socialhub.profile.web.dto;

import com.socialhub.profile.domain.AccountVisibility;
import com.socialhub.profile.domain.MessagePermission;

public record UpdatePrivacyRequest(
        AccountVisibility accountVisibility,
        MessagePermission messagePermission,
        Boolean showActivity) {}
