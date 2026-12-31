package com.socialhub.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "auth_user")
public class AuthUser {

    @Id
    private UUID id;

    @Column(nullable = false, length = 320)
    private String email;

    @Column(name = "normalized_email", nullable = false, length = 320, unique = true)
    private String normalizedEmail;

    @Column(nullable = false, length = 50)
    private String username;

    @Column(name = "normalized_username", nullable = false, length = 50, unique = true)
    private String normalizedUsername;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AuthUser() {}

    public AuthUser(
            UUID id,
            String email,
            String normalizedEmail,
            String username,
            String normalizedUsername,
            String passwordHash,
            AccountStatus status,
            Instant createdAt,
            Instant updatedAt) {
        this.id = id;
        this.email = email;
        this.normalizedEmail = normalizedEmail;
        this.username = username;
        this.normalizedUsername = normalizedUsername;
        this.passwordHash = passwordHash;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getNormalizedEmail() {
        return normalizedEmail;
    }

    public String getUsername() {
        return username;
    }

    public String getNormalizedUsername() {
        return normalizedUsername;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /**
     * Changes the username, updating both the display and normalized forms.
     */
    public void setUsername(String username) {
        this.username = username;
        this.normalizedUsername = username.toLowerCase(java.util.Locale.ROOT);
        this.updatedAt = java.time.Instant.now();
    }

    public void setEmail(String email) {
        this.email = email;
        this.normalizedEmail = email.toLowerCase(java.util.Locale.ROOT);
        this.updatedAt = java.time.Instant.now();
    }

    public void setNormalizedEmail(String normalizedEmail) {
        this.normalizedEmail = normalizedEmail;
        this.updatedAt = java.time.Instant.now();
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
        this.updatedAt = java.time.Instant.now();
    }
}
