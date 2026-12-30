package com.socialhub.feed.service;

import com.socialhub.feed.domain.FeedCheckpoint;
import com.socialhub.feed.domain.FeedEdge;
import com.socialhub.feed.domain.FeedEntry;
import com.socialhub.feed.domain.ProcessedEvent;
import com.socialhub.feed.domain.RelationType;
import com.socialhub.feed.repository.FeedCheckpointRepository;
import com.socialhub.feed.repository.FeedEdgeRepository;
import com.socialhub.feed.repository.FeedEntryRepository;
import com.socialhub.feed.repository.ProcessedEventRepository;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FeedProjectionService {

    private final FeedEntryRepository feedEntryRepository;
    private final FeedEdgeRepository feedEdgeRepository;
    private final FeedCheckpointRepository checkpointRepository;
    private final ProcessedEventRepository processedEventRepository;

    public FeedProjectionService(
            FeedEntryRepository feedEntryRepository,
            FeedEdgeRepository feedEdgeRepository,
            FeedCheckpointRepository checkpointRepository,
            ProcessedEventRepository processedEventRepository) {
        this.feedEntryRepository = feedEntryRepository;
        this.feedEdgeRepository = feedEdgeRepository;
        this.checkpointRepository = checkpointRepository;
        this.processedEventRepository = processedEventRepository;
    }

    @Transactional
    public boolean tryBeginEvent(UUID eventId) {
        if (processedEventRepository.existsById(eventId)) {
            return false;
        }
        processedEventRepository.save(new ProcessedEvent(eventId, Instant.now()));
        return true;
    }

    @Transactional
    public void onPostPublished(
            UUID postId, UUID authorId, String audience, Instant postCreatedAt, Instant eventAt) {
        Instant now = Instant.now();
        Set<UUID> recipients = new LinkedHashSet<>();
        recipients.add(authorId);
        if (!"ONLY_ME".equalsIgnoreCase(audience)) {
            for (FeedEdge edge : feedEdgeRepository.findByAuthorId(authorId)) {
                recipients.add(edge.getOwnerUserId());
            }
        }
        for (UUID ownerId : recipients) {
            if (!feedEntryRepository.existsByOwnerUserIdAndPostId(ownerId, postId)) {
                feedEntryRepository.save(
                        new FeedEntry(UUID.randomUUID(), ownerId, postId, authorId, postCreatedAt, now));
            }
            advanceCheckpoint(ownerId, eventAt, now);
        }
    }

    @Transactional
    public void onPostDeleted(UUID postId) {
        feedEntryRepository.deleteByPostId(postId);
    }

    @Transactional
    public void onFriendshipEstablished(UUID userA, UUID userB) {
        Instant now = Instant.now();
        addEdge(userA, userB, RelationType.FRIEND, now);
        addEdge(userB, userA, RelationType.FRIEND, now);
    }

    @Transactional
    public void onFriendshipRemoved(UUID userA, UUID userB) {
        feedEdgeRepository.deleteEdge(userA, userB, RelationType.FRIEND);
        feedEdgeRepository.deleteEdge(userB, userA, RelationType.FRIEND);
        if (!feedEdgeRepository.existsByOwnerUserIdAndAuthorId(userA, userB)) {
            feedEntryRepository.deleteByOwnerUserIdAndAuthorId(userA, userB);
        }
        if (!feedEdgeRepository.existsByOwnerUserIdAndAuthorId(userB, userA)) {
            feedEntryRepository.deleteByOwnerUserIdAndAuthorId(userB, userA);
        }
    }

    @Transactional
    public void onFollowAccepted(UUID followerId, UUID followeeId) {
        addEdge(followerId, followeeId, RelationType.FOLLOW, Instant.now());
    }

    @Transactional
    public void onFollowRemoved(UUID followerId, UUID followeeId) {
        feedEdgeRepository.deleteEdge(followerId, followeeId, RelationType.FOLLOW);
        if (!feedEdgeRepository.existsByOwnerUserIdAndAuthorId(followerId, followeeId)) {
            feedEntryRepository.deleteByOwnerUserIdAndAuthorId(followerId, followeeId);
        }
    }

    @Transactional
    public void onUserBlocked(UUID blockerId, UUID blockedId) {
        feedEdgeRepository.deleteAllBetween(blockerId, blockedId);
        feedEdgeRepository.deleteAllBetween(blockedId, blockerId);
        feedEntryRepository.deleteByOwnerUserIdAndAuthorId(blockerId, blockedId);
        feedEntryRepository.deleteByOwnerUserIdAndAuthorId(blockedId, blockerId);
    }

    private void addEdge(UUID ownerUserId, UUID authorId, RelationType type, Instant now) {
        if (!feedEdgeRepository.existsByOwnerUserIdAndAuthorIdAndRelationType(ownerUserId, authorId, type)) {
            feedEdgeRepository.save(new FeedEdge(UUID.randomUUID(), ownerUserId, authorId, type, now));
        }
    }

    private void advanceCheckpoint(UUID ownerUserId, Instant eventAt, Instant now) {
        FeedCheckpoint checkpoint = checkpointRepository
                .findById(ownerUserId)
                .orElseGet(() -> new FeedCheckpoint(ownerUserId, eventAt, now));
        checkpoint.advance(eventAt, now);
        checkpointRepository.save(checkpoint);
    }
}
