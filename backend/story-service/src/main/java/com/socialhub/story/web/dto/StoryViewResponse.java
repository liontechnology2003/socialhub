package com.socialhub.story.web.dto;

import java.time.Instant;
import java.util.UUID;

public record StoryViewResponse(UUID storyId, UUID viewerId, Instant viewedAt, long viewCount) {}
