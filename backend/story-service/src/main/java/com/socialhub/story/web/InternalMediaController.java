package com.socialhub.story.web;

import com.socialhub.platform.common.security.CurrentUser;
import com.socialhub.story.service.StoryService;
import com.socialhub.story.web.dto.MediaVisibilityResponse;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/media")
public class InternalMediaController {

    private final StoryService storyService;

    public InternalMediaController(StoryService storyService) {
        this.storyService = storyService;
    }

    @GetMapping("/{mediaId}/visibility")
    public MediaVisibilityResponse visibility(@PathVariable UUID mediaId, @RequestParam UUID viewerId) {
        UUID callerId = CurrentUser.requireId();
        if (!callerId.equals(viewerId)) {
            return new MediaVisibilityResponse(mediaId, viewerId, false);
        }
        return new MediaVisibilityResponse(
                mediaId, viewerId, storyService.isMediaVisibleToViewer(mediaId, viewerId));
    }
}
