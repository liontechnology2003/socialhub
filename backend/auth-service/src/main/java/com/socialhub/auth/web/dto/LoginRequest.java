package com.socialhub.auth.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "Email or username is required.")
                @Size(max = 320, message = "Email or username is too long.")
                String identifier,
        @NotBlank(message = "Password is required.") @Size(max = 72, message = "Password is too long.")
                String password) {}
