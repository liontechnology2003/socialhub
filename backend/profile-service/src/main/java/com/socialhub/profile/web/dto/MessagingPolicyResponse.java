package com.socialhub.profile.web.dto;

import com.socialhub.profile.domain.MessagePermission;
import java.util.UUID;

/** Internal messaging policy lookup consumed by Messaging Service. */
public record MessagingPolicyResponse(UUID userId, MessagePermission messagePermission) {}
