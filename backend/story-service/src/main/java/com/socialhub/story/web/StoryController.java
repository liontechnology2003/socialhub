package com.socialhub.story.web;

import com.socialhub.story.service.StoryService;
import com.socialhub.story.web.dto.CreateStoryRequest;
import com.socialhub.story.web.dto.StoryFeedResponse;
import com.socialhub.story.web.dto.StoryResponse;
import com.socialhub.story.web.dto.StoryViewResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/stories")
public class StoryController {

    private final StoryService storyService;

    public StoryController(StoryService storyService) {
        this.storyService = storyService;
    }

    @PostMapping
    public ResponseEntity<StoryResponse> publish(@Valid @RequestBody CreateStoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(storyService.publish(request));
    }

    @GetMapping("/feed")
    public StoryFeedResponse feed() {
        return storyService.getFeed();
    }

    @PostMapping("/{storyId}/views")
    public StoryViewResponse recordView(@PathVariable UUID storyId) {
        return storyService.recordView(storyId);
    }

    @DeleteMapping("/{storyId}")
    public ResponseEntity<Void> delete(@PathVariable UUID storyId) {
        storyService.delete(storyId);
        return ResponseEntity.noContent().build();
    }
}
