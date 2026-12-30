package com.socialhub.profile.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "privacy_settings")
public class PrivacySettings {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_visibility", nullable = false, length = 16)
    private AccountVisibility accountVisibility;

    @Enumerated(EnumType.STRING)
    @Column(name = "message_permission", nullable = false, length = 24)
    private MessagePermission messagePermission;

    @Column(name = "show_activity", nullable = false)
    private boolean showActivity;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PrivacySettings() {}

    public PrivacySettings(UUID userId, Instant now) {
        this.userId = userId;
        this.accountVisibility = AccountVisibility.PUBLIC;
        this.messagePermission = MessagePermission.EVERYONE;
        this.showActivity = true;
        this.updatedAt = now;
    }

    public UUID getUserId() {
        return userId;
    }

    public AccountVisibility getAccountVisibility() {
        return accountVisibility;
    }

    public MessagePermission getMessagePermission() {
        return messagePermission;
    }

    public boolean isShowActivity() {
        return showActivity;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void update(
            AccountVisibility accountVisibility,
            MessagePermission messagePermission,
            Boolean showActivity,
            Instant now) {
        if (accountVisibility != null) {
            this.accountVisibility = accountVisibility;
        }
        if (messagePermission != null) {
            this.messagePermission = messagePermission;
        }
        if (showActivity != null) {
            this.showActivity = showActivity;
        }
        this.updatedAt = now;
    }
}
