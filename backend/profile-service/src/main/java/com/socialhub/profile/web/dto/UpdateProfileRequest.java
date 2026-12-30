package com.socialhub.profile.web.dto;

import jakarta.validation.constraints.Size;
import java.util.UUID;

public record UpdateProfileRequest(
        @Size(min = 1, max = 100, message = "Display name must be 1-100 characters.") String displayName,
        @Size(max = 500, message = "Bio must be at most 500 characters.") String bio,
        UUID avatarMediaId,
        UUID coverMediaId) {}
