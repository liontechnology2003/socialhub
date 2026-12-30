package com.socialhub.socialgraph.web.dto;

import java.time.Instant;
import java.util.UUID;

/** Friendship representation from the requesting user's perspective. */
public record FriendshipResponse(UUID id, UUID userId, Instant createdAt) {}
