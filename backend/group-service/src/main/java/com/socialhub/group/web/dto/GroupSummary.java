package com.socialhub.group.web.dto;

import com.socialhub.group.domain.GroupVisibility;
import java.time.Instant;
import java.util.UUID;

/** Summary of a group for list views. */
public record GroupSummary(
        UUID id,
        String name,
        String description,
        GroupVisibility visibility,
        UUID ownerId,
        Instant createdAt,
        Instant updatedAt,
        boolean isOwner,
        boolean isMember) {

    public static GroupSummary from(
            com.socialhub.group.domain.Group g,
            boolean isOwner,
            boolean isMember) {
        return new GroupSummary(
                g.getId(),
                g.getName(),
                g.getDescription(),
                g.getVisibility(),
                g.getOwnerId(),
                g.getCreatedAt(),
                g.getUpdatedAt(),
                isOwner,
                isMember);
    }
}
