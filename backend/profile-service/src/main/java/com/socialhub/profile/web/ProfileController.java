package com.socialhub.profile.web;

import com.socialhub.platform.common.security.CurrentUser;
import com.socialhub.profile.service.ProfileService;
import com.socialhub.profile.web.dto.MyProfileResponse;
import com.socialhub.profile.web.dto.PrivacySettingsResponse;
import com.socialhub.profile.web.dto.PublicProfileResponse;
import com.socialhub.profile.web.dto.UpdatePrivacyRequest;
import com.socialhub.profile.web.dto.UpdateProfileRequest;
import com.socialhub.profile.web.dto.UserSearchResponse;
import jakarta.validation.Valid;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping("/users/{userId}")
    public PublicProfileResponse getPublicProfile(@PathVariable UUID userId) {
        UUID viewerId = CurrentUser.id().orElse(null);
        return profileService.getPublicProfileWithPresence(userId, viewerId);
    }

    @GetMapping("/users/search")
    public Page<UserSearchResponse> searchUsers(
            @RequestParam String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("displayName").ascending());
        return profileService.searchUsers(q, pageable);
    }

    @GetMapping("/me/profile")
    public MyProfileResponse getMyProfile() {
        return profileService.getMyProfile();
    }

    @PatchMapping("/me/profile")
    public MyProfileResponse updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        return profileService.updateProfile(request);
    }

    @GetMapping("/me/privacy")
    public PrivacySettingsResponse getPrivacy() {
        return profileService.getPrivacy();
    }

    @PatchMapping("/me/privacy")
    public PrivacySettingsResponse updatePrivacy(@Valid @RequestBody UpdatePrivacyRequest request) {
        return profileService.updatePrivacy(request);
    }
}
