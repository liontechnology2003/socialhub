package com.socialhub.messaging.web.dto;

import java.util.UUID;

/** Request to send a message. */
public record SendMessageRequest(
        String content,
        UUID mediaId,
        String caption,
        Integer durationSeconds) {}
