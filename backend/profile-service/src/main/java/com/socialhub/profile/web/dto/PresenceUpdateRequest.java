package com.socialhub.profile.web.dto;

import java.util.UUID;

public record PresenceUpdateRequest(
        UUID userId,
        boolean online) {}