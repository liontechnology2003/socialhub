package com.socialhub.media.web;

import com.socialhub.media.domain.MediaAsset;
import com.socialhub.media.domain.MediaStatus;
import com.socialhub.media.repository.MediaAssetRepository;
import com.socialhub.platform.common.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Service-to-service endpoints for media validation.
 * These paths are intentionally not routed by the API Gateway; callers must still present a valid user JWT.
 */
@RestController
@RequestMapping("/internal/media")
public class InternalMediaController {

    private final MediaAssetRepository mediaRepository;

    public InternalMediaController(MediaAssetRepository mediaRepository) {
        this.mediaRepository = mediaRepository;
    }

    /**
     * Validates that media exists, is READY, and is owned by the given user.
     * Used by messaging-service when sending a media message attachment.
     */
    @GetMapping("/{mediaId}/validate-for-message")
    public MediaValidationResponse validateForMessage(
            @PathVariable UUID mediaId,
            @RequestParam UUID ownerId) {
        MediaAsset media = mediaRepository.findById(mediaId).orElse(null);
        boolean valid = media != null
                && media.getStatus() == MediaStatus.READY
                && media.getOwnerId().equals(ownerId);
        return new MediaValidationResponse(valid);
    }

    public record MediaValidationResponse(boolean valid) {}
}