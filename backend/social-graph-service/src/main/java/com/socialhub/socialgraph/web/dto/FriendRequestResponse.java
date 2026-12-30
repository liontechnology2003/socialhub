package com.socialhub.socialgraph.web.dto;

import com.socialhub.socialgraph.domain.FriendRequest;
import java.time.Instant;
import java.util.UUID;

public record FriendRequestResponse(
        UUID id,
        UUID senderId,
        UUID recipientId,
        String status,
        Instant createdAt,
        Instant respondedAt) {

    public static FriendRequestResponse from(FriendRequest request) {
        return new FriendRequestResponse(
                request.getId(),
                request.getSenderId(),
                request.getRecipientId(),
                request.getStatus().name(),
                request.getCreatedAt(),
                request.getRespondedAt());
    }
}
