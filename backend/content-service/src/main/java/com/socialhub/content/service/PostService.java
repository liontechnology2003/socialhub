package com.socialhub.content.service;

import com.socialhub.content.client.MediaServiceClient;
import com.socialhub.content.client.MediaServiceClient.MediaInfo;
import com.socialhub.content.client.ProfileServiceClient.UserProfileInfo;
import com.socialhub.content.config.ContentProperties;
import com.socialhub.content.config.DatabasePlatform;
import com.socialhub.content.domain.Audience;
import com.socialhub.content.domain.Comment;
import com.socialhub.content.domain.CommentStatus;
import com.socialhub.content.domain.Post;
import com.socialhub.content.domain.PostMedia;
import com.socialhub.content.domain.PostStatus;
import com.socialhub.content.domain.Reaction;
import com.socialhub.content.domain.ReactionType;
import com.socialhub.content.repository.CommentRepository;
import com.socialhub.content.repository.PostMediaRepository;
import com.socialhub.content.repository.PostRepository;
import com.socialhub.content.repository.PostRepository.PostSearchHit;
import com.socialhub.content.repository.PostShareRepository;
import com.socialhub.content.repository.ReactionRepository;
import com.socialhub.content.service.PostAccessService.AccessiblePost;
import com.socialhub.content.service.PostVisibilityService.ViewerContext;
import com.socialhub.content.web.dto.AuthorResponse;
import com.socialhub.content.web.dto.CommentResponse;
import com.socialhub.content.web.dto.CreatePostRequest;
import com.socialhub.content.web.dto.PageResponse;
import com.socialhub.content.web.dto.PostMediaResponse;
import com.socialhub.content.web.dto.PostResponse;
import com.socialhub.content.web.dto.PostSearchResponse;
import com.socialhub.content.web.dto.UpdatePostRequest;
import com.socialhub.platform.common.outbox.OutboxService;
import com.socialhub.platform.common.security.CurrentUser;
import com.socialhub.platform.common.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PostService {

    private final PostRepository postRepository;
    private final PostMediaRepository postMediaRepository;
    private final CommentRepository commentRepository;
    private final ReactionRepository reactionRepository;
    private final PostShareRepository postShareRepository;
    private final PostAccessService postAccessService;
    private final PostVisibilityService visibilityService;
    private final MediaServiceClient mediaServiceClient;
    /** Bounds how many candidate batches a search page scans when many posts are hidden from the viewer. */
    private static final int MAX_SEARCH_BATCHES = 8;

    private final OutboxService outboxService;
    private final ContentProperties properties;
    private final DatabasePlatform databasePlatform;

    public PostService(
            PostRepository postRepository,
            PostMediaRepository postMediaRepository,
            CommentRepository commentRepository,
            ReactionRepository reactionRepository,
            PostShareRepository postShareRepository,
            PostAccessService postAccessService,
            PostVisibilityService visibilityService,
            MediaServiceClient mediaServiceClient,
            OutboxService outboxService,
            ContentProperties properties,
            DatabasePlatform databasePlatform) {
        this.postRepository = postRepository;
        this.postMediaRepository = postMediaRepository;
        this.commentRepository = commentRepository;
        this.reactionRepository = reactionRepository;
        this.postShareRepository = postShareRepository;
        this.postAccessService = postAccessService;
        this.visibilityService = visibilityService;
        this.mediaServiceClient = mediaServiceClient;
        this.outboxService = outboxService;
        this.properties = properties;
        this.databasePlatform = databasePlatform;
    }

    @Transactional
    public PostResponse create(CreatePostRequest request) {
        UUID authorId = CurrentUser.requireId();
        String body = normalizeBody(request.body());
        validateBodyLength(body);
        List<UUID> mediaIds = request.mediaIds() == null ? List.of() : request.mediaIds();
        validateMedia(authorId, mediaIds);
        if (body == null && mediaIds.isEmpty()) {
            throw validation("body: a post must contain text or at least one image");
        }
        boolean commentsEnabled = request.commentsEnabled() == null || request.commentsEnabled();
        Instant now = Instant.now();
        Post post = postRepository.save(
                new Post(UUID.randomUUID(), authorId, body, request.audience(), commentsEnabled, now));
        saveMediaLinks(post.getId(), mediaIds);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("postId", post.getId());
        payload.put("authorId", authorId);
        payload.put("audience", post.getAudience().name());
        payload.put("mediaIds", mediaIds);
        payload.put("createdAt", now);
        outboxService.enqueue("PostPublished", post.getId(), payload);

        ViewerContext context = visibilityService.loadContext(authorId, authorId);
        return toResponse(post, context, true);
    }

    @Transactional(readOnly = true)
    public PostResponse get(UUID postId) {
        UUID viewerId = CurrentUser.requireId();
        AccessiblePost accessible = postAccessService.requireAccessible(viewerId, postId);
        return toResponse(accessible.post(), accessible.context(), true);
    }

    @Transactional(readOnly = true)
    public PageResponse<PostResponse> listByAuthor(UUID authorId, String cursor, Integer limit) {
        UUID viewerId = CurrentUser.requireId();
        int pageSize = resolvePageSize(limit);
        Cursor decoded = decodeCursor(cursor);
        ViewerContext context;
        try {
            context = visibilityService.loadContext(viewerId, authorId);
        } catch (ApiException ex) {
            if (ex.getStatus() == HttpStatus.NOT_FOUND) {
                throw PostAccessService.postNotFound();
            }
            throw ex;
        }
        List<Post> candidates = decoded == null
                ? postRepository.findFirstPageByAuthor(
                        authorId, PostStatus.PUBLISHED, PageRequest.of(0, pageSize + 1))
                : postRepository.findPageByAuthorBefore(
                        authorId,
                        PostStatus.PUBLISHED,
                        decoded.createdAt(),
                        decoded.id(),
                        PageRequest.of(0, pageSize + 1));
        boolean hasMore = candidates.size() > pageSize;
        List<Post> scanned = hasMore ? candidates.subList(0, pageSize) : candidates;
        List<PostResponse> items = new ArrayList<>();
        for (Post post : scanned) {
            if (visibilityService.canView(post, context)) {
                items.add(toResponse(post, context, false));
            }
        }
        String nextCursor = hasMore ? encodeCursor(scanned.get(scanned.size() - 1)) : null;
        return new PageResponse<>(items, nextCursor, hasMore);
    }

    @Transactional(readOnly = true)
    public PageResponse<PostSearchResponse> searchPosts(String query, String cursor, Integer limit) {
        int pageSize = resolvePageSize(limit);
        if (query == null || query.trim().isEmpty()) {
            return new PageResponse<>(List.of(), null, false);
        }
        String trimmed = query.trim();
        UUID viewerId = CurrentUser.requireId();
        int batchSize = Math.max(pageSize + 1, 25);
        Map<UUID, ViewerContext> contextCache = new HashMap<>();
        List<VisiblePost> visible = new ArrayList<>();

        if (databasePlatform.isPostgres()) {
            collectPostgresMatches(trimmed, cursor, pageSize, batchSize, viewerId, contextCache, visible);
        } else {
            collectFallbackMatches(trimmed, cursor, pageSize, batchSize, viewerId, contextCache, visible);
        }

        boolean hasMore = visible.size() > pageSize;
        int resultCount = Math.min(pageSize, visible.size());
        List<PostSearchResponse> items = new ArrayList<>(resultCount);
        for (int i = 0; i < resultCount; i++) {
            VisiblePost match = visible.get(i);
            items.add(toSearchResponse(match.post(), match.context()));
        }
        String nextCursor = hasMore ? encodeSearchCursor(visible.get(pageSize - 1).position()) : null;
        return new PageResponse<>(items, nextCursor, hasMore);
    }

    private void collectPostgresMatches(
            String query,
            String cursor,
            int pageSize,
            int batchSize,
            UUID viewerId,
            Map<UUID, ViewerContext> contextCache,
            List<VisiblePost> visible) {
        SearchCursor position = decodeSearchCursor(cursor, true);
        for (int round = 0; round < MAX_SEARCH_BATCHES && visible.size() <= pageSize; round++) {
            List<PostSearchHit> hits = position == null
                    ? postRepository.searchFullTextFirst(query, batchSize)
                    : postRepository.searchFullTextAfter(
                            query, position.relevance(), position.createdAt(), position.id(), batchSize);
            if (hits.isEmpty()) {
                return;
            }
            Map<UUID, Post> postsById = loadPostsById(hits.stream().map(PostSearchHit::getId).toList());
            for (PostSearchHit hit : hits) {
                Post post = postsById.get(hit.getId());
                if (post == null) {
                    continue;
                }
                ViewerContext context = resolveContext(viewerId, post.getAuthorId(), contextCache);
                if (context != null && visibilityService.canView(post, context)) {
                    visible.add(new VisiblePost(
                            post,
                            context,
                            new SearchCursor(hit.getRelevance(), hit.getCreatedAt(), hit.getId())));
                    if (visible.size() > pageSize) {
                        return;
                    }
                }
            }
            if (hits.size() < batchSize) {
                return;
            }
            PostSearchHit last = hits.get(hits.size() - 1);
            position = new SearchCursor(last.getRelevance(), last.getCreatedAt(), last.getId());
        }
    }

    private void collectFallbackMatches(
            String query,
            String cursor,
            int pageSize,
            int batchSize,
            UUID viewerId,
            Map<UUID, ViewerContext> contextCache,
            List<VisiblePost> visible) {
        SearchCursor position = decodeSearchCursor(cursor, false);
        for (int round = 0; round < MAX_SEARCH_BATCHES && visible.size() <= pageSize; round++) {
            List<Post> posts = position == null
                    ? postRepository.searchFallbackFirst(
                            query, PostStatus.PUBLISHED, PageRequest.of(0, batchSize))
                    : postRepository.searchFallbackAfter(
                            query,
                            PostStatus.PUBLISHED,
                            position.createdAt(),
                            position.id(),
                            PageRequest.of(0, batchSize));
            if (posts.isEmpty()) {
                return;
            }
            for (Post post : posts) {
                ViewerContext context = resolveContext(viewerId, post.getAuthorId(), contextCache);
                if (context != null && visibilityService.canView(post, context)) {
                    visible.add(new VisiblePost(
                            post,
                            context,
                            new SearchCursor(null, post.getCreatedAt(), post.getId())));
                    if (visible.size() > pageSize) {
                        return;
                    }
                }
            }
            if (posts.size() < batchSize) {
                return;
            }
            Post last = posts.get(posts.size() - 1);
            position = new SearchCursor(null, last.getCreatedAt(), last.getId());
        }
    }

    private Map<UUID, Post> loadPostsById(List<UUID> ids) {
        Map<UUID, Post> postsById = new HashMap<>();
        for (Post post : postRepository.findAllById(ids)) {
            postsById.put(post.getId(), post);
        }
        return postsById;
    }

    private ViewerContext resolveContext(
            UUID viewerId, UUID authorId, Map<UUID, ViewerContext> contextCache) {
        if (contextCache.containsKey(authorId)) {
            return contextCache.get(authorId);
        }
        ViewerContext context;
        try {
            context = visibilityService.loadContext(viewerId, authorId);
        } catch (ApiException ex) {
            if (ex.getStatus() == HttpStatus.NOT_FOUND) {
                contextCache.put(authorId, null);
                return null;
            }
            throw ex;
        }
        contextCache.put(authorId, context);
        return context;
    }

    private PostSearchResponse toSearchResponse(Post post, ViewerContext context) {
        String bodyPreview = post.getBody();
        if (bodyPreview != null && bodyPreview.length() > 200) {
            bodyPreview = bodyPreview.substring(0, 200) + "...";
        }
        List<PostMediaResponse> media = loadMedia(post.getId());
        long reactionCount = reactionRepository.countByPostId(post.getId());
        long commentCount = commentRepository.countByPostIdAndStatus(post.getId(), CommentStatus.ACTIVE);
        long shareCount = postShareRepository.countByOriginalPostId(post.getId());
        UserProfileInfo author = context.author();

        return new PostSearchResponse(
                post.getId(),
                post.getAuthorId(),
                author.displayName(),
                author.avatarMediaId(),
                bodyPreview,
                media,
                post.getAudience(),
                post.getStatus(),
                (int) reactionCount,
                (int) commentCount,
                (int) shareCount,
                post.getCreatedAt());
    }

    private static String encodeSearchCursor(SearchCursor cursor) {
        String raw = cursor.relevance() == null
                ? "like|" + cursor.createdAt() + "|" + cursor.id()
                : "fts|" + cursor.relevance() + "|" + cursor.createdAt() + "|" + cursor.id();
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static SearchCursor decodeSearchCursor(String cursor, boolean fullText) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = decoded.split("\\|");
            if (fullText) {
                if (parts.length != 4 || !"fts".equals(parts[0])) {
                    throw new IllegalArgumentException("Invalid full-text cursor");
                }
                return new SearchCursor(
                        Double.parseDouble(parts[1]),
                        Instant.parse(parts[2]),
                        UUID.fromString(parts[3]));
            }
            if (parts.length != 3 || !"like".equals(parts[0])) {
                throw new IllegalArgumentException("Invalid fallback cursor");
            }
            return new SearchCursor(
                    null,
                    Instant.parse(parts[1]),
                    UUID.fromString(parts[2]));
        } catch (RuntimeException ex) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "INVALID_CURSOR", "The pagination cursor is invalid.");
        }
    }

    @Transactional
    public PostResponse update(UUID postId, UpdatePostRequest request) {
        UUID requesterId = CurrentUser.requireId();
        Post post = postRepository.findById(postId).orElseThrow(PostAccessService::postNotFound);
        if (!post.getAuthorId().equals(requesterId)) {
            // Returns 404 when the post is hidden from this viewer, 403 when it is visible but owned by someone else.
            postAccessService.requireAccessible(requesterId, postId);
            throw new ApiException(
                    HttpStatus.FORBIDDEN, "POST_NOT_OWNED", "You can only edit your own posts.");
        }
        if (request.body() == null
                && request.audience() == null
                && request.commentsEnabled() == null
                && request.mediaIds() == null) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REQUEST",
                    "At least one post field must be provided.");
        }

        boolean bodyChanged = request.body() != null;
        String newBody = bodyChanged ? normalizeBody(request.body()) : post.getBody();
        validateBodyLength(newBody);

        List<UUID> existingMediaIds = postMediaRepository.findByPostIdOrderByPositionAsc(postId).stream()
                .map(PostMedia::getMediaId)
                .toList();
        List<UUID> resultingMediaIds = request.mediaIds() != null ? request.mediaIds() : existingMediaIds;
        if (request.mediaIds() != null) {
            validateMedia(requesterId, resultingMediaIds);
        }
        if (newBody == null && resultingMediaIds.isEmpty()) {
            throw validation("body: a post must contain text or at least one image");
        }

        Instant now = Instant.now();
        post.update(newBody, bodyChanged, request.audience(), request.commentsEnabled(), now);
        postRepository.save(post);
        if (request.mediaIds() != null) {
            postMediaRepository.deleteAllByPostId(postId);
            saveMediaLinks(postId, resultingMediaIds);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("postId", post.getId());
        payload.put("authorId", post.getAuthorId());
        payload.put("audience", post.getAudience().name());
        payload.put("updatedAt", now);
        outboxService.enqueue("PostUpdated", post.getId(), payload);

        ViewerContext context = visibilityService.loadContext(requesterId, post.getAuthorId());
        return toResponse(post, context, true);
    }

    @Transactional
    public void delete(UUID postId) {
        UUID requesterId = CurrentUser.requireId();
        Post post = postRepository.findById(postId).orElseThrow(PostAccessService::postNotFound);
        if (!post.getAuthorId().equals(requesterId)) {
            postAccessService.requireAccessible(requesterId, postId);
            throw new ApiException(
                    HttpStatus.FORBIDDEN, "POST_NOT_OWNED", "You can only delete your own posts.");
        }
        postMediaRepository.deleteAllByPostId(postId);
        reactionRepository.deleteAllByPostId(postId);
        postShareRepository.deleteAllByOriginalPostId(postId);
        commentRepository.deleteAllByPostId(postId);
        postRepository.delete(post);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("postId", postId);
        payload.put("authorId", requesterId);
        outboxService.enqueue("PostDeleted", postId, payload);
    }

    private void validateMedia(UUID authorId, List<UUID> mediaIds) {
        if (mediaIds.size() > properties.maxMediaPerPost()) {
            throw validation("mediaIds: at most " + properties.maxMediaPerPost() + " images are allowed");
        }
        if (new HashSet<>(mediaIds).size() != mediaIds.size()) {
            throw validation("mediaIds: media must not be duplicated");
        }
        for (UUID mediaId : mediaIds) {
            if (mediaId == null) {
                throw validation("mediaIds: must not contain null values");
            }
            MediaInfo info = mediaServiceClient.getMedia(mediaId);
            if (!authorId.equals(info.ownerId())) {
                throw new ApiException(
                        HttpStatus.FORBIDDEN,
                        "MEDIA_NOT_OWNED",
                        "Attached media must belong to the post author.");
            }
            if (!"READY".equalsIgnoreCase(info.status())) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "MEDIA_NOT_READY",
                        "Attached media must be READY.");
            }
        }
    }

    private void saveMediaLinks(UUID postId, List<UUID> mediaIds) {
        for (int i = 0; i < mediaIds.size(); i++) {
            postMediaRepository.save(new PostMedia(UUID.randomUUID(), postId, mediaIds.get(i), i));
        }
    }

    private void validateBodyLength(String body) {
        if (body != null && body.length() > properties.maxBodyLength()) {
            throw validation("body: must be at most " + properties.maxBodyLength() + " characters");
        }
    }

    private PostResponse toResponse(Post post, ViewerContext context, boolean includeComments) {
        UUID viewerId = context.viewerId();
        List<PostMediaResponse> media = loadMedia(post.getId());
        List<Reaction> reactions = reactionRepository.findByPostId(post.getId());
        Map<String, Long> reactionCounts = emptyReactionCounts();
        ReactionType viewerReaction = null;
        for (Reaction reaction : reactions) {
            reactionCounts.merge(reaction.getReactionType().name(), 1L, Long::sum);
            if (reaction.getUserId().equals(viewerId)) {
                viewerReaction = reaction.getReactionType();
            }
        }
        long commentCount = commentRepository.countByPostIdAndStatus(post.getId(), CommentStatus.ACTIVE);
        long shareCount = postShareRepository.countByOriginalPostId(post.getId());
        List<CommentResponse> comments = List.of();
        if (includeComments) {
            List<Comment> activeComments = commentRepository
                    .findByPostIdAndStatusOrderByCreatedAtAscIdAsc(post.getId(), CommentStatus.ACTIVE);
            comments = activeComments.stream().map(comment -> toComment(comment, viewerId)).toList();
        }
        return new PostResponse(
                post.getId(),
                post.getAuthorId(),
                new AuthorResponse(
                        context.author().userId(),
                        context.author().displayName(),
                        context.author().accountVisibility()),
                post.getBody(),
                post.getAudience(),
                post.getStatus(),
                post.isCommentsEnabled(),
                media,
                reactionCounts,
                reactions.size(),
                commentCount,
                shareCount,
                viewerReaction,
                post.getAuthorId().equals(viewerId),
                comments,
                post.getCreatedAt(),
                post.getUpdatedAt());
    }

    private List<PostMediaResponse> loadMedia(UUID postId) {
        List<PostMedia> links = postMediaRepository.findByPostIdOrderByPositionAsc(postId);
        List<PostMediaResponse> media = new ArrayList<>();
        for (PostMedia link : links) {
            try {
                MediaInfo info = mediaServiceClient.getMedia(link.getMediaId());
                media.add(new PostMediaResponse(
                        link.getMediaId(),
                        info.mimeType(),
                        info.sizeBytes(),
                        info.width(),
                        info.height(),
                        info.url()));
            } catch (ApiException ex) {
                if (ex.getStatus() == HttpStatus.NOT_FOUND) {
                    continue;
                }
                throw ex;
            }
        }
        return media;
    }

    static Map<String, Long> emptyReactionCounts() {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (ReactionType type : ReactionType.values()) {
            counts.put(type.name(), 0L);
        }
        return counts;
    }

    static CommentResponse toComment(Comment comment, UUID viewerId) {
        return new CommentResponse(
                comment.getId(),
                comment.getPostId(),
                comment.getAuthorId(),
                comment.getParentCommentId(),
                comment.getBody(),
                comment.getCreatedAt(),
                comment.getUpdatedAt(),
                !comment.getUpdatedAt().equals(comment.getCreatedAt()),
                comment.getAuthorId().equals(viewerId));
    }

    private int resolvePageSize(Integer limit) {
        int pageSize = limit == null ? 10 : limit;
        if (pageSize < 1 || pageSize > properties.maxPageSize()) {
            throw validation("limit: must be between 1 and " + properties.maxPageSize());
        }
        return pageSize;
    }

    private static String normalizeBody(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String encodeCursor(Post post) {
        String raw = post.getCreatedAt() + "|" + post.getId();
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static Cursor decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            int separator = decoded.indexOf('|');
            if (separator <= 0 || separator == decoded.length() - 1) {
                throw new IllegalArgumentException("Missing cursor separator");
            }
            return new Cursor(
                    Instant.parse(decoded.substring(0, separator)),
                    UUID.fromString(decoded.substring(separator + 1)));
        } catch (RuntimeException ex) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "INVALID_CURSOR", "The pagination cursor is invalid.");
        }
    }

    private static ApiException validation(String detail) {
        return new ApiException(
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Request validation failed.", List.of(detail));
    }

    private record Cursor(Instant createdAt, UUID id) {}

    private record VisiblePost(Post post, ViewerContext context, SearchCursor position) {}

    private record SearchCursor(Double relevance, Instant createdAt, UUID id) {}
}
