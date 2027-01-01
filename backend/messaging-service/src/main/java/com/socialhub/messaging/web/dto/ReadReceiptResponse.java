package com.socialhub.messaging.web.dto;

import java.time.Instant;
import java.util.UUID;

/** Read receipt broadcast to conversation participants. */
public record ReadReceiptResponse(UUID conversationId, UUID userId, UUID messageId, Instant readAt) {}
