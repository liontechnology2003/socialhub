package com.socialhub.feed.service;

import com.socialhub.feed.client.ContentServiceClient;
import com.socialhub.feed.domain.FeedEntry;
import com.socialhub.feed.repository.FeedEntryRepository;
import com.socialhub.feed.web.dto.FeedPageResponse;
import com.socialhub.platform.common.security.CurrentUser;
import com.socialhub.platform.common.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

/**
 * Reads chronological candidate feed entries and re-authorizes each post via
 * Content Service before returning it (SRS BR-23, BR-24).
 */
@Service
public class FeedQueryService {

    private final FeedEntryRepository feedEntryRepository;
    private final ContentServiceClient contentServiceClient;
    private final int maxPageSize;

    public FeedQueryService(
            FeedEntryRepository feedEntryRepository,
            ContentServiceClient contentServiceClient,
            @Value("${socialhub.feed.max-page-size:50}") int maxPageSize) {
        this.feedEntryRepository = feedEntryRepository;
        this.contentServiceClient = contentServiceClient;
        this.maxPageSize = maxPageSize;
    }

    @Transactional(readOnly = true)
    public FeedPageResponse getFeed(String cursor, Integer limit) {
        UUID viewerId = CurrentUser.requireId();
        int pageSize = resolvePageSize(limit);
        Cursor decoded = decodeCursor(cursor);

        List<FeedEntry> candidates = decoded == null
                ? feedEntryRepository.findFirstPage(viewerId, PageRequest.of(0, pageSize + 1))
                : feedEntryRepository.findPageBefore(
                        viewerId, decoded.postCreatedAt(), decoded.id(), PageRequest.of(0, pageSize + 1));

        boolean hasMore = candidates.size() > pageSize;
        List<FeedEntry> scanned = hasMore ? candidates.subList(0, pageSize) : candidates;
        List<JsonNode> items = new ArrayList<>();
        for (FeedEntry entry : scanned) {
            Optional<JsonNode> authorized = contentServiceClient.getAuthorizedPost(entry.getPostId());
            authorized.ifPresent(items::add);
        }
        String nextCursor = hasMore ? encodeCursor(scanned.get(scanned.size() - 1)) : null;
        return new FeedPageResponse(items, nextCursor, hasMore);
    }

    private int resolvePageSize(Integer limit) {
        int pageSize = limit == null ? 20 : limit;
        if (pageSize < 1 || pageSize > maxPageSize) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Request validation failed.",
                    List.of("limit: must be between 1 and " + maxPageSize));
        }
        return pageSize;
    }

    private static String encodeCursor(FeedEntry entry) {
        String raw = entry.getPostCreatedAt() + "|" + entry.getId();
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
                throw new IllegalArgumentException("Invalid separator");
            }
            return new Cursor(
                    Instant.parse(decoded.substring(0, separator)),
                    UUID.fromString(decoded.substring(separator + 1)));
        } catch (RuntimeException ex) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "INVALID_CURSOR", "The pagination cursor is invalid.");
        }
    }

    private record Cursor(Instant postCreatedAt, UUID id) {}
}
