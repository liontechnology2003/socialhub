package com.socialhub.auth.web.dto;

import com.socialhub.auth.domain.AuthUser;
import java.time.Instant;
import java.util.UUID;

public record UserSummary(UUID id, String email, String username, String status, Instant createdAt) {

    public static UserSummary from(AuthUser user) {
        return new UserSummary(
                user.getId(),
                user.getEmail(),
                user.getUsername(),
                user.getStatus().name(),
                user.getCreatedAt());
    }
}
