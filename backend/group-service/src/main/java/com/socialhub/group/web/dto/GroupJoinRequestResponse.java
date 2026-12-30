package com.socialhub.group.web.dto;

import com.socialhub.group.domain.GroupJoinRequest;
import java.time.Instant;
import java.util.UUID;

/** Response for a group join request. */
public record GroupJoinRequestResponse(
        UUID id,
        UUID groupId,
        UUID userId,
        String status,
        Instant createdAt,
        Instant updatedAt) {

    public static GroupJoinRequestResponse from(GroupJoinRequest r) {
        return new GroupJoinRequestResponse(
                r.getId(),
                r.getGroupId(),
                r.getUserId(),
                r.getStatus().name(),
                r.getCreatedAt(),
                r.getUpdatedAt());
    }
}
