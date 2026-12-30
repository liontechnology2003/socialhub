package com.socialhub.socialgraph.service;

import com.socialhub.platform.common.outbox.OutboxService;
import com.socialhub.platform.common.security.CurrentUser;
import com.socialhub.platform.common.web.ApiException;
import com.socialhub.socialgraph.client.AccountVisibility;
import com.socialhub.socialgraph.client.AccountVisibilityClient;
import com.socialhub.socialgraph.domain.FollowRelationship;
import com.socialhub.socialgraph.domain.FollowStatus;
import com.socialhub.socialgraph.repository.FollowRelationshipRepository;
import com.socialhub.socialgraph.repository.UserBlockRepository;
import com.socialhub.socialgraph.web.dto.ConnectionResponse;
import com.socialhub.socialgraph.web.dto.FollowRequestResponse;
import com.socialhub.socialgraph.web.dto.FollowResponse;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FollowService {

    private final FollowRelationshipRepository followRepository;
    private final UserBlockRepository userBlockRepository;
    private final AccountVisibilityClient accountVisibilityClient;
    private final OutboxService outboxService;

    public FollowService(
            FollowRelationshipRepository followRepository,
            UserBlockRepository userBlockRepository,
            AccountVisibilityClient accountVisibilityClient,
            OutboxService outboxService) {
        this.followRepository = followRepository;
        this.userBlockRepository = userBlockRepository;
        this.accountVisibilityClient = accountVisibilityClient;
        this.outboxService = outboxService;
    }

    @Transactional
    public FollowResponse follow(UUID targetId) {
        UUID followerId = CurrentUser.requireId();
        requireNotSelf(followerId, targetId);
        if (userBlockRepository.countBetween(followerId, targetId) > 0) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "USER_BLOCKED",
                    "A block prevents this interaction between the users.");
        }
        var existing = followRepository.findByFollowerIdAndFolloweeId(followerId, targetId);
        if (existing.isPresent()) {
            return FollowResponse.from(existing.get());
        }

        AccountVisibility visibility = accountVisibilityClient.getAccountVisibility(targetId);
        Instant now = Instant.now();
        FollowStatus status =
                visibility == AccountVisibility.PUBLIC ? FollowStatus.ACTIVE : FollowStatus.PENDING;
        FollowRelationship relationship = new FollowRelationship(
                UUID.randomUUID(), followerId, targetId, status, now, now);
        followRepository.saveAndFlush(relationship);
        if (status == FollowStatus.ACTIVE) {
            enqueueFollowAccepted(relationship, now);
        }
        return FollowResponse.from(relationship);
    }

    @Transactional
    public void unfollow(UUID targetId) {
        UUID followerId = CurrentUser.requireId();
        requireNotSelf(followerId, targetId);
        var existing = followRepository.findByFollowerIdAndFolloweeId(followerId, targetId);
        if (existing.isEmpty()) {
            return;
        }
        FollowRelationship relationship = existing.get();
        followRepository.delete(relationship);
        if (relationship.getStatus() == FollowStatus.ACTIVE) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("relationshipId", relationship.getId());
            payload.put("followerId", relationship.getFollowerId());
            payload.put("followeeId", relationship.getFolloweeId());
            payload.put("removedAt", Instant.now());
            outboxService.enqueue("FollowRemoved", relationship.getId(), payload);
        }
    }

    @Transactional(readOnly = true)
    public List<FollowRequestResponse> listIncomingFollowRequests() {
        UUID userId = CurrentUser.requireId();
        return followRepository.findByFolloweeIdAndStatusOrderByUpdatedAtDesc(userId, FollowStatus.PENDING)
                .stream()
                .map(relationship ->
                        new FollowRequestResponse(relationship.getId(), relationship.getFollowerId(), relationship.getCreatedAt()))
                .toList();
    }

    @Transactional
    public FollowResponse acceptFollowRequest(UUID relationshipId) {
        UUID callerId = CurrentUser.requireId();
        FollowRelationship relationship = requireRelationship(relationshipId);
        if (!relationship.getFolloweeId().equals(callerId)) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN, "FORBIDDEN", "Only the account owner can approve follow requests.");
        }
        if (relationship.getStatus() != FollowStatus.PENDING) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "FOLLOW_REQUEST_NOT_PENDING", "The follow request is no longer pending.");
        }
        if (userBlockRepository.countBetween(relationship.getFollowerId(), relationship.getFolloweeId()) > 0) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "USER_BLOCKED",
                    "A block prevents this interaction between the users.");
        }
        Instant now = Instant.now();
        relationship.activate(now);
        followRepository.save(relationship);
        enqueueFollowAccepted(relationship, now);
        return FollowResponse.from(relationship);
    }

    @Transactional
    public void rejectFollowRequest(UUID relationshipId) {
        UUID callerId = CurrentUser.requireId();
        FollowRelationship relationship = requireRelationship(relationshipId);
        if (!relationship.getFolloweeId().equals(callerId)) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN, "FORBIDDEN", "Only the account owner can reject follow requests.");
        }
        if (relationship.getStatus() != FollowStatus.PENDING) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "FOLLOW_REQUEST_NOT_PENDING", "The follow request is no longer pending.");
        }
        followRepository.delete(relationship);
    }

    @Transactional(readOnly = true)
    public List<ConnectionResponse> listFollowers() {
        UUID userId = CurrentUser.requireId();
        return followRepository.findByFolloweeIdAndStatusOrderByUpdatedAtDesc(userId, FollowStatus.ACTIVE)
                .stream()
                .map(relationship -> new ConnectionResponse(relationship.getFollowerId(), relationship.getUpdatedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ConnectionResponse> listFollowing() {
        UUID userId = CurrentUser.requireId();
        return followRepository.findByFollowerIdAndStatusOrderByUpdatedAtDesc(userId, FollowStatus.ACTIVE)
                .stream()
                .map(relationship -> new ConnectionResponse(relationship.getFolloweeId(), relationship.getUpdatedAt()))
                .toList();
    }

    private void enqueueFollowAccepted(FollowRelationship relationship, Instant acceptedAt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("relationshipId", relationship.getId());
        payload.put("followerId", relationship.getFollowerId());
        payload.put("followeeId", relationship.getFolloweeId());
        payload.put("acceptedAt", acceptedAt);
        outboxService.enqueue("FollowAccepted", relationship.getId(), payload);
    }

    private FollowRelationship requireRelationship(UUID relationshipId) {
        return followRepository
                .findById(relationshipId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "FOLLOW_REQUEST_NOT_FOUND", "The follow request does not exist."));
    }

    private static void requireNotSelf(UUID callerId, UUID targetId) {
        if (callerId.equals(targetId)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "SELF_ACTION_NOT_ALLOWED", "You cannot follow or unfollow yourself.");
        }
    }
}
