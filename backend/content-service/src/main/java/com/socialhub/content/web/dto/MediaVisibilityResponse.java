package com.socialhub.content.web.dto;

import java.util.UUID;

public record MediaVisibilityResponse(UUID mediaId, UUID viewerId, boolean visible) {}
