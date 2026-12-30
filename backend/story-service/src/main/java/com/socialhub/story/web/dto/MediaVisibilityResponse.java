package com.socialhub.story.web.dto;

import java.util.UUID;

public record MediaVisibilityResponse(UUID mediaId, UUID viewerId, boolean visible) {}
