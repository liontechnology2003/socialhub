package com.socialhub.auth.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Email is required.")
                @Email(message = "Email must be a valid email address.")
                @Size(max = 320, message = "Email must be at most 320 characters.")
                String email,
        @NotBlank(message = "Username is required.")
                @Pattern(
                        regexp = "^[A-Za-z0-9._]{3,30}$",
                        message = "Username must be 3-30 characters using letters, digits, dots or underscores.")
                String username,
        @NotBlank(message = "Password is required.")
                @Pattern(
                        regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{12,72}$",
                        message =
                                "Password must be 12-72 characters and include upper case, lower case, a digit and a symbol.")
                String password) {}
