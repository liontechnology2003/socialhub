package com.socialhub.profile.service;

import com.socialhub.platform.common.outbox.OutboxService;
import com.socialhub.platform.common.security.CurrentUser;
import com.socialhub.platform.common.web.ApiException;
import com.socialhub.profile.config.DatabasePlatform;
import com.socialhub.profile.domain.AccountVisibility;
import com.socialhub.profile.domain.PrivacySettings;
import com.socialhub.profile.domain.UserProfile;
import com.socialhub.profile.repository.PrivacySettingsRepository;
import com.socialhub.profile.repository.UserProfileRepository;
import com.socialhub.profile.web.dto.MyProfileResponse;
import com.socialhub.profile.web.dto.PrivacySettingsResponse;
import com.socialhub.profile.web.dto.PublicProfileResponse;
import com.socialhub.profile.web.dto.UpdatePrivacyRequest;
import com.socialhub.profile.web.dto.UpdateProfileRequest;
import com.socialhub.profile.web.dto.UserSearchResponse;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileService {

    private final UserProfileRepository profileRepository;
    private final PrivacySettingsRepository privacyRepository;
    private final OutboxService outboxService;
    private final DatabasePlatform databasePlatform;

    public ProfileService(
            UserProfileRepository profileRepository,
            PrivacySettingsRepository privacyRepository,
            OutboxService outboxService,
            DatabasePlatform databasePlatform) {
        this.profileRepository = profileRepository;
        this.privacyRepository = privacyRepository;
        this.outboxService = outboxService;
        this.databasePlatform = databasePlatform;
    }

    /** Idempotently creates the default profile and privacy settings for a registered user. */
    @Transactional
    public void createProfileIfAbsent(UUID userId, String username) {
        loadOrCreate(userId, username);
    }

    @Transactional
    public MyProfileResponse getMyProfile() {
        UUID userId = CurrentUser.requireId();
        Stored stored = loadOrCreate(userId, CurrentUser.username().orElse("User"));
        return toMyProfile(stored, CurrentUser.username().orElse("User"));
    }

    @Transactional
    public PublicProfileResponse getPublicProfile(UUID userId) {
        UUID viewerId = CurrentUser.id().orElse(null);
        boolean self = userId.equals(viewerId);
        UserProfile profile = profileRepository
                .findById(userId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "PROFILE_NOT_FOUND", "The requested profile does not exist."));
        PrivacySettings privacy = privacyRepository
                .findById(userId)
                .orElseGet(() -> privacyRepository.save(new PrivacySettings(userId, Instant.now())));

        if (!self && privacy.getAccountVisibility() == AccountVisibility.PRIVATE) {
            return new PublicProfileResponse(
                    userId,
                    profile.getDisplayName(),
                    null,
                    null,
                    null,
                    AccountVisibility.PRIVATE,
                    true,
                    null,
                    null);
        }
        return new PublicProfileResponse(
                userId,
                profile.getDisplayName(),
                profile.getBio(),
                profile.getAvatarMediaId(),
                profile.getCoverMediaId(),
                privacy.getAccountVisibility(),
                false,
                null,
                null);
    }

    /** Returns the target user's messaging permission, or 404 when no profile exists. */
    @Transactional
    public com.socialhub.profile.domain.MessagePermission getMessagePermission(UUID userId) {
        if (!profileRepository.existsById(userId)) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND, "PROFILE_NOT_FOUND", "The requested profile does not exist.");
        }
        PrivacySettings privacy = privacyRepository
                .findById(userId)
                .orElseGet(() -> privacyRepository.save(new PrivacySettings(userId, Instant.now())));
        return privacy.getMessagePermission();
    }

    /** Updates the user's online presence. Called by messaging-service on STOMP connect/disconnect. */
    @Transactional
    public void updatePresence(UUID userId, boolean online) {
        UserProfile profile = profileRepository.findById(userId).orElse(null);
        if (profile == null) {
            return; // Fail silently for internal calls
        }
        Instant now = Instant.now();
        profile.updatePresence(online, now);
        profileRepository.save(profile);
    }

    /** Marks users as offline if they have been online for longer than the stale threshold. */
    @Transactional
    public void markStaleUsersOffline(Instant staleThreshold) {
        profileRepository.findByOnlineTrueAndUpdatedAtBefore(staleThreshold)
                .forEach(profile -> {
                    profile.updatePresence(false, Instant.now());
                    profileRepository.save(profile);
                });
    }

    @Transactional
    public PublicProfileResponse getPublicProfileWithPresence(UUID userId, UUID viewerId) {
        boolean self = userId.equals(viewerId);
        UserProfile profile = profileRepository
                .findById(userId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "PROFILE_NOT_FOUND", "The requested profile does not exist."));
        PrivacySettings privacy = privacyRepository
                .findById(userId)
                .orElseGet(() -> privacyRepository.save(new PrivacySettings(userId, Instant.now())));

        if (!self && privacy.getAccountVisibility() == AccountVisibility.PRIVATE) {
            return new PublicProfileResponse(
                    userId,
                    profile.getDisplayName(),
                    null,
                    null,
                    null,
                    AccountVisibility.PRIVATE,
                    true,
                    null,
                    null);
        }

        Boolean online = null;
        Instant lastSeenAt = null;
        if (self || privacy.isShowActivity()) {
            online = profile.isOnline();
            lastSeenAt = profile.getLastSeenAt();
        }

        return new PublicProfileResponse(
                userId,
                profile.getDisplayName(),
                profile.getBio(),
                profile.getAvatarMediaId(),
                profile.getCoverMediaId(),
                privacy.getAccountVisibility(),
                false,
                online,
                lastSeenAt);
    }

    @Transactional
    public MyProfileResponse updateProfile(UpdateProfileRequest request) {
        UUID userId = CurrentUser.requireId();
        String username = CurrentUser.username().orElse("User");
        Stored stored = loadOrCreate(userId, username);

        String displayName = request.displayName();
        if (displayName != null) {
            displayName = displayName.trim();
            if (displayName.isEmpty()) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Display name must not be blank.");
            }
        }
        String bio = request.bio() == null ? null : request.bio().trim();
        stored.profile().update(
                displayName,
                bio,
                request.avatarMediaId(),
                request.coverMediaId(),
                Instant.now());
        profileRepository.save(stored.profile());
        return toMyProfile(stored, username);
    }

    @Transactional
    public PrivacySettingsResponse getPrivacy() {
        UUID userId = CurrentUser.requireId();
        Stored stored = loadOrCreate(userId, CurrentUser.username().orElse("User"));
        return toPrivacy(stored.privacy());
    }

    @Transactional
    public PrivacySettingsResponse updatePrivacy(UpdatePrivacyRequest request) {
        if (request.accountVisibility() == null
                && request.messagePermission() == null
                && request.showActivity() == null) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REQUEST",
                    "At least one privacy setting must be provided.");
        }
        UUID userId = CurrentUser.requireId();
        Stored stored = loadOrCreate(userId, CurrentUser.username().orElse("User"));
        PrivacySettings privacy = stored.privacy();
        AccountVisibility previousVisibility = privacy.getAccountVisibility();
        privacy.update(
                request.accountVisibility(),
                request.messagePermission(),
                request.showActivity(),
                Instant.now());
        privacyRepository.save(privacy);

        if (previousVisibility != privacy.getAccountVisibility()) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("userId", userId);
            payload.put("accountVisibility", privacy.getAccountVisibility().name());
            payload.put("changedAt", privacy.getUpdatedAt());
            outboxService.enqueue("ProfilePrivacyChanged", userId, payload);
        }
        return toPrivacy(privacy);
    }

    private Stored loadOrCreate(UUID userId, String username) {
        Optional<UserProfile> existingProfile = profileRepository.findById(userId);
        if (existingProfile.isPresent()) {
            UserProfile profile = existingProfile.get();
            syncUsername(profile, username);
            PrivacySettings privacy = privacyRepository
                    .findById(userId)
                    .orElseGet(() -> privacyRepository.saveAndFlush(
                            new PrivacySettings(userId, Instant.now())));
            return new Stored(profile, privacy);
        }
        Instant now = Instant.now();
        String normalizedUsername = normalizeUsername(username);
        String displayName = normalizedUsername == null ? "User" : normalizedUsername;
        UserProfile profile = profileRepository.saveAndFlush(
                new UserProfile(userId, displayName, normalizedUsername, now));
        PrivacySettings privacy = privacyRepository.saveAndFlush(new PrivacySettings(userId, now));
        return new Stored(profile, privacy);
    }

    private void syncUsername(UserProfile profile, String username) {
        String normalizedUsername = normalizeUsername(username);
        if (normalizedUsername == null || normalizedUsername.equals(profile.getUsername())) {
            return;
        }
        profile.updateUsername(normalizedUsername, Instant.now());
        profileRepository.save(profile);
    }

    private static String normalizeUsername(String username) {
        if (username == null || username.isBlank()) {
            return null;
        }
        String trimmed = username.trim();
        return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
    }

    private static MyProfileResponse toMyProfile(Stored stored, String username) {
        UserProfile profile = stored.profile();
        PrivacySettings privacy = stored.privacy();
        return new MyProfileResponse(
                profile.getUserId(),
                profile.getDisplayName(),
                profile.getBio(),
                profile.getAvatarMediaId(),
                profile.getCoverMediaId(),
                privacy.getAccountVisibility(),
                privacy.getMessagePermission(),
                privacy.isShowActivity(),
                profile.getCreatedAt(),
                profile.getUpdatedAt(),
                username);
    }

    private static PrivacySettingsResponse toPrivacy(PrivacySettings privacy) {
        return new PrivacySettingsResponse(
                privacy.getAccountVisibility(),
                privacy.getMessagePermission(),
                privacy.isShowActivity(),
                privacy.getUpdatedAt());
    }

    /**
     * Searches users by display name or username.
     * Returns lightweight summaries for search results, respecting account visibility and
     * activity-presence privacy settings.
     */
    @Transactional(readOnly = true)
    public Page<UserSearchResponse> searchUsers(String query, Pageable pageable) {
        if (query == null || query.trim().isEmpty()) {
            return Page.empty(pageable);
        }
        String trimmed = query.trim();
        Page<UserProfile> profiles = databasePlatform.isPostgres()
                ? profileRepository.searchByDisplayNameOrUsername(
                        trimmed, toLikePattern(trimmed), pageable)
                : profileRepository.searchByDisplayNameOrUsernameFallback(trimmed, pageable);
        if (profiles.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, profiles.getTotalElements());
        }
        List<UUID> userIds = profiles.getContent().stream().map(UserProfile::getUserId).toList();
        Map<UUID, PrivacySettings> privacyByUser = privacyRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(PrivacySettings::getUserId, Function.identity()));
        UUID viewerId = CurrentUser.id().orElse(null);
        List<UserSearchResponse> items = profiles.getContent().stream()
                .map(profile -> toUserSearchResponse(
                        profile, privacyByUser.get(profile.getUserId()), viewerId))
                .toList();
        return new PageImpl<>(items, pageable, profiles.getTotalElements());
    }

    private UserSearchResponse toUserSearchResponse(
            UserProfile profile, PrivacySettings privacy, UUID viewerId) {
        boolean self = profile.getUserId().equals(viewerId);
        AccountVisibility visibility =
                privacy == null ? AccountVisibility.PUBLIC : privacy.getAccountVisibility();
        boolean restricted = !self && visibility == AccountVisibility.PRIVATE;
        // Match public profile behavior: private accounts hide presence, and showActivity hides it otherwise.
        boolean showActivity = self || (!restricted && (privacy == null || privacy.isShowActivity()));
        return new UserSearchResponse(
                profile.getUserId(),
                profile.getDisplayName(),
                profile.getUsername(),
                restricted ? null : profile.getAvatarMediaId(),
                visibility,
                restricted,
                showActivity ? profile.isOnline() : null,
                showActivity ? profile.getLastSeenAt() : null);
    }

    private static String toLikePattern(String query) {
        String escaped = query.replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + escaped + "%";
    }

    private record Stored(UserProfile profile, PrivacySettings privacy) {}
}
