package com.socialhub.auth.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangeEmailRequest(
        @NotBlank(message = "Current password is required.")
        String currentPassword,

        @NotBlank(message = "New email is required.")
        @Email(message = "Invalid email format.")
        @Size(max = 320, message = "Email must be at most 320 characters.")
        String newEmail) {}