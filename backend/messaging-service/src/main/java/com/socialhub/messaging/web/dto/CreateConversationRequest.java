package com.socialhub.messaging.web.dto;

import java.util.UUID;

/** Request to create a new direct conversation. */
public record CreateConversationRequest(UUID otherUserId) {}
