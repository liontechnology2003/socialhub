package com.socialhub.socialgraph.web.dto;

import java.time.Instant;
import java.util.UUID;

public record FollowRequestResponse(UUID id, UUID followerId, Instant createdAt) {}
