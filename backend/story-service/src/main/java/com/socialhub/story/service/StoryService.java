package com.socialhub.story.service;

import com.socialhub.platform.common.outbox.OutboxService;
import com.socialhub.platform.common.security.CurrentUser;
import com.socialhub.platform.common.web.ApiException;
import com.socialhub.story.client.MediaServiceClient;
import com.socialhub.story.client.MediaServiceClient.MediaInfo;
import com.socialhub.story.client.RelationshipClient;
import com.socialhub.story.config.StoryProperties;
import com.socialhub.story.domain.Story;
import com.socialhub.story.domain.StoryStatus;
import com.socialhub.story.domain.StoryView;
import com.socialhub.story.repository.StoryRepository;
import com.socialhub.story.repository.StoryViewRepository;
import com.socialhub.story.service.StoryVisibilityService.ViewerContext;
import com.socialhub.story.web.dto.CreateStoryRequest;
import com.socialhub.story.web.dto.StoryFeedResponse;
import com.socialhub.story.web.dto.StoryResponse;
import com.socialhub.story.web.dto.StoryViewResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StoryService {

    private final StoryRepository storyRepository;
    private final StoryViewRepository storyViewRepository;
    private final MediaServiceClient mediaServiceClient;
    private final RelationshipClient relationshipClient;
    private final StoryVisibilityService visibilityService;
    private final OutboxService outboxService;
    private final StoryProperties properties;

    public StoryService(
            StoryRepository storyRepository,
            StoryViewRepository storyViewRepository,
            MediaServiceClient mediaServiceClient,
            RelationshipClient relationshipClient,
            StoryVisibilityService visibilityService,
            OutboxService outboxService,
            StoryProperties properties) {
        this.storyRepository = storyRepository;
        this.storyViewRepository = storyViewRepository;
        this.mediaServiceClient = mediaServiceClient;
        this.relationshipClient = relationshipClient;
        this.visibilityService = visibilityService;
        this.outboxService = outboxService;
        this.properties = properties;
    }

    @Transactional
    public StoryResponse publish(CreateStoryRequest request) {
        UUID ownerId = CurrentUser.requireId();
        MediaInfo media = mediaServiceClient.getMedia(request.mediaId());
        if (!ownerId.equals(media.ownerId())) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "MEDIA_NOT_OWNED",
                    "Attached media must belong to the story owner.");
        }
        if (!"READY".equalsIgnoreCase(media.status())) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "MEDIA_NOT_READY", "Attached media must be READY.");
        }

        String caption = normalizeCaption(request.caption());
        if (caption != null && caption.length() > properties.maxCaptionLength()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Request validation failed.",
                    List.of("caption: must be at most " + properties.maxCaptionLength() + " characters"));
        }

        Instant now = Instant.now();
        Instant expiresAt = now.plus(properties.ttl());
        Story story = storyRepository.save(new Story(
                UUID.randomUUID(), ownerId, request.mediaId(), caption, request.audience(), now, expiresAt));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("storyId", story.getId());
        payload.put("ownerId", ownerId);
        payload.put("audience", story.getAudience().name());
        payload.put("expiresAt", expiresAt);
        outboxService.enqueue("StoryPublished", story.getId(), payload);

        ViewerContext context = visibilityService.loadContext(ownerId, ownerId);
        return toResponse(story, context, media.url(), false, 0);
    }

    @Transactional(readOnly = true)
    public StoryFeedResponse getFeed() {
        UUID viewerId = CurrentUser.requireId();
        Instant now = Instant.now();
        Set<UUID> candidateOwners = new LinkedHashSet<>();
        candidateOwners.add(viewerId);
        candidateOwners.addAll(relationshipClient.listConnectedAuthorIds());

        List<Story> candidates =
                storyRepository.findActiveForOwners(candidateOwners, StoryStatus.ACTIVE, now);
        Map<UUID, ViewerContext> contexts = new HashMap<>();
        List<StoryResponse> items = new ArrayList<>();

        for (Story story : candidates) {
            ViewerContext context = contexts.get(story.getOwnerId());
            if (context == null) {
                try {
                    context = visibilityService.loadContext(viewerId, story.getOwnerId());
                    contexts.put(story.getOwnerId(), context);
                } catch (ApiException ex) {
                    if (ex.getStatus() == HttpStatus.NOT_FOUND) {
                        continue;
                    }
                    throw ex;
                }
            }
            if (!visibilityService.canView(story, context, now)) {
                continue;
            }
            String mediaUrl = loadMediaUrl(story.getMediaId());
            boolean viewed = storyViewRepository.existsByStoryIdAndViewerId(story.getId(), viewerId);
            long viewCount = story.getOwnerId().equals(viewerId)
                    ? storyViewRepository.countByStoryId(story.getId())
                    : 0;
            items.add(toResponse(story, context, mediaUrl, viewed, viewCount));
        }
        return new StoryFeedResponse(items);
    }

    @Transactional
    public StoryViewResponse recordView(UUID storyId) {
        UUID viewerId = CurrentUser.requireId();
        Instant now = Instant.now();
        Story story = storyRepository.findById(storyId).orElseThrow(StoryService::storyNotFound);
        ViewerContext context = loadContextOrNotFound(viewerId, story.getOwnerId());
        if (!visibilityService.canView(story, context, now)) {
            throw storyNotFound();
        }
        StoryView view = storyViewRepository.findByStoryIdAndViewerId(storyId, viewerId).orElse(null);
        if (view == null) {
            try {
                view = storyViewRepository.saveAndFlush(
                        new StoryView(UUID.randomUUID(), storyId, viewerId, now));
            } catch (DataIntegrityViolationException ex) {
                view = storyViewRepository
                        .findByStoryIdAndViewerId(storyId, viewerId)
                        .orElseThrow(() -> ex);
            }
        }
        long viewCount = storyViewRepository.countByStoryId(storyId);
        return new StoryViewResponse(storyId, viewerId, view.getViewedAt(), viewCount);
    }

    @Transactional
    public void delete(UUID storyId) {
        UUID requesterId = CurrentUser.requireId();
        Instant now = Instant.now();
        Story story = storyRepository.findById(storyId).orElseThrow(StoryService::storyNotFound);
        if (!story.isActiveAt(now)) {
            throw storyNotFound();
        }
        if (!story.getOwnerId().equals(requesterId)) {
            ViewerContext context = loadContextOrNotFound(requesterId, story.getOwnerId());
            if (!visibilityService.canView(story, context, now)) {
                throw storyNotFound();
            }
            throw new ApiException(
                    HttpStatus.FORBIDDEN, "STORY_NOT_OWNED", "You can only delete your own stories.");
        }
        story.delete();
        storyRepository.save(story);
    }

    @Transactional(readOnly = true)
    public boolean isMediaVisibleToViewer(UUID mediaId, UUID viewerId) {
        Instant now = Instant.now();
        List<Story> stories = storyRepository.findByMediaId(mediaId);
        for (Story story : stories) {
            if (!story.isActiveAt(now)) {
                continue;
            }
            if (story.getOwnerId().equals(viewerId)) {
                return true;
            }
            ViewerContext context;
            try {
                context = visibilityService.loadContext(viewerId, story.getOwnerId());
            } catch (ApiException ex) {
                if (ex.getStatus() == HttpStatus.NOT_FOUND) {
                    continue;
                }
                throw ex;
            }
            if (visibilityService.canView(story, context, now)) {
                return true;
            }
        }
        return false;
    }

    private ViewerContext loadContextOrNotFound(UUID viewerId, UUID ownerId) {
        try {
            return visibilityService.loadContext(viewerId, ownerId);
        } catch (ApiException ex) {
            if (ex.getStatus() == HttpStatus.NOT_FOUND) {
                throw storyNotFound();
            }
            throw ex;
        }
    }

    private String loadMediaUrl(UUID mediaId) {
        try {
            return mediaServiceClient.getMedia(mediaId).url();
        } catch (ApiException ex) {
            if (ex.getStatus() == HttpStatus.NOT_FOUND) {
                return null;
            }
            throw ex;
        }
    }

    private static StoryResponse toResponse(
            Story story, ViewerContext context, String mediaUrl, boolean viewedByViewer, long viewCount) {
        return new StoryResponse(
                story.getId(),
                story.getOwnerId(),
                context.owner().displayName(),
                story.getMediaId(),
                mediaUrl,
                story.getCaption(),
                story.getAudience(),
                viewedByViewer,
                viewCount,
                story.getOwnerId().equals(context.viewerId()),
                story.getCreatedAt(),
                story.getExpiresAt());
    }

    private static String normalizeCaption(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static ApiException storyNotFound() {
        return new ApiException(
                HttpStatus.NOT_FOUND, "STORY_NOT_FOUND", "The requested story does not exist.");
    }
}
