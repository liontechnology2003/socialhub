package com.socialhub.profile.web;

import com.socialhub.profile.service.ProfileService;
import com.socialhub.profile.web.dto.MessagingPolicyResponse;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service endpoints. These paths are intentionally not routed by the
 * API Gateway; callers must still present a valid user JWT.
 */
@RestController
@RequestMapping("/internal/users")
public class InternalProfileController {

    private final ProfileService profileService;

    public InternalProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping("/{userId}/messaging-policy")
    public MessagingPolicyResponse messagingPolicy(@PathVariable UUID userId) {
        return new MessagingPolicyResponse(userId, profileService.getMessagePermission(userId));
    }
}
