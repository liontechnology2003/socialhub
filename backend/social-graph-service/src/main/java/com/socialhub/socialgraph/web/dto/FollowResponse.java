package com.socialhub.socialgraph.web.dto;

import com.socialhub.socialgraph.domain.FollowRelationship;
import java.time.Instant;
import java.util.UUID;

public record FollowResponse(
        UUID id,
        UUID followerId,
        UUID followeeId,
        String status,
        Instant createdAt,
        Instant updatedAt) {

    public static FollowResponse from(FollowRelationship relationship) {
        return new FollowResponse(
                relationship.getId(),
                relationship.getFollowerId(),
                relationship.getFolloweeId(),
                relationship.getStatus().name(),
                relationship.getCreatedAt(),
                relationship.getUpdatedAt());
    }
}
