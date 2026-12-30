package com.socialhub.content.web;

import com.socialhub.content.service.MediaVisibilityService;
import com.socialhub.content.web.dto.MediaVisibilityResponse;
import com.socialhub.platform.common.security.CurrentUser;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service endpoint used by Media Service to check whether the caller
 * may see media attached to a post. Not routed by the API Gateway; the answer
 * is always scoped to the authenticated caller.
 */
@RestController
@RequestMapping("/internal/media")
public class InternalMediaController {

    private final MediaVisibilityService mediaVisibilityService;

    public InternalMediaController(MediaVisibilityService mediaVisibilityService) {
        this.mediaVisibilityService = mediaVisibilityService;
    }

    @GetMapping("/{mediaId}/visibility")
    public MediaVisibilityResponse visibility(@PathVariable UUID mediaId, @RequestParam UUID viewerId) {
        UUID callerId = CurrentUser.requireId();
        if (!callerId.equals(viewerId)) {
            return new MediaVisibilityResponse(mediaId, viewerId, false);
        }
        boolean visible = mediaVisibilityService.isVisibleToViewer(mediaId, viewerId);
        return new MediaVisibilityResponse(mediaId, viewerId, visible);
    }
}
