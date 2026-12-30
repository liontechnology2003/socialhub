package com.socialhub.socialgraph.web.dto;

import java.time.Instant;
import java.util.UUID;

/** A related user (friend, follower, following or blocked account). */
public record ConnectionResponse(UUID userId, Instant since) {}
