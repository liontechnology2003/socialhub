package com.socialhub.group.web.dto;

import com.socialhub.group.domain.GroupMember;
import java.time.Instant;
import java.util.UUID;

/** Response for a group member. */
public record GroupMemberResponse(
        UUID groupId,
        UUID userId,
        String role,
        Instant joinedAt) {

    public static GroupMemberResponse from(GroupMember m) {
        return new GroupMemberResponse(
                m.getGroupId(), m.getUserId(), m.getRole().name(), m.getJoinedAt());
    }
}
