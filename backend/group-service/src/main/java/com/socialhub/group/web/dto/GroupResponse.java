package com.socialhub.group.web.dto;

import com.socialhub.group.domain.GroupVisibility;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Detailed group response. */
public record GroupResponse(
        UUID id,
        String name,
        String description,
        GroupVisibility visibility,
        UUID ownerId,
        Instant createdAt,
        Instant updatedAt,
        List<UUID> memberIds) {

    public static GroupResponse from(
            com.socialhub.group.domain.Group g, List<UUID> memberIds) {
        return new GroupResponse(
                g.getId(),
                g.getName(),
                g.getDescription(),
                g.getVisibility(),
                g.getOwnerId(),
                g.getCreatedAt(),
                g.getUpdatedAt(),
                memberIds);
    }
}
