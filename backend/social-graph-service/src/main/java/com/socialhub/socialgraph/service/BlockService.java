package com.socialhub.socialgraph.service;

import com.socialhub.platform.common.outbox.OutboxService;
import com.socialhub.platform.common.security.CurrentUser;
import com.socialhub.platform.common.web.ApiException;
import com.socialhub.socialgraph.domain.FollowRelationship;
import com.socialhub.socialgraph.domain.FollowStatus;
import com.socialhub.socialgraph.domain.FriendRequest;
import com.socialhub.socialgraph.domain.FriendRequestStatus;
import com.socialhub.socialgraph.domain.Friendship;
import com.socialhub.socialgraph.domain.UserBlock;
import com.socialhub.socialgraph.domain.UserBlockId;
import com.socialhub.socialgraph.domain.UuidOrder;
import com.socialhub.socialgraph.repository.FollowRelationshipRepository;
import com.socialhub.socialgraph.repository.FriendRequestRepository;
import com.socialhub.socialgraph.repository.FriendshipRepository;
import com.socialhub.socialgraph.repository.UserBlockRepository;
import com.socialhub.socialgraph.web.dto.ConnectionResponse;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BlockService {

    private final UserBlockRepository userBlockRepository;
    private final FriendshipRepository friendshipRepository;
    private final FollowRelationshipRepository followRepository;
    private final FriendRequestRepository friendRequestRepository;
    private final OutboxService outboxService;

    public BlockService(
            UserBlockRepository userBlockRepository,
            FriendshipRepository friendshipRepository,
            FollowRelationshipRepository followRepository,
            FriendRequestRepository friendRequestRepository,
            OutboxService outboxService) {
        this.userBlockRepository = userBlockRepository;
        this.friendshipRepository = friendshipRepository;
        this.followRepository = followRepository;
        this.friendRequestRepository = friendRequestRepository;
        this.outboxService = outboxService;
    }

    /**
     * Creates the block and removes conflicting relationships (BR-13): friendship,
     * follow relationships in both directions and pending friend requests.
     */
    @Transactional
    public void block(UUID targetId) {
        UUID blockerId = CurrentUser.requireId();
        if (blockerId.equals(targetId)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "SELF_ACTION_NOT_ALLOWED", "You cannot block yourself.");
        }
        Instant now = Instant.now();
        if (!userBlockRepository.existsByBlockerIdAndBlockedId(blockerId, targetId)) {
            userBlockRepository.saveAndFlush(new UserBlock(blockerId, targetId, now));
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("blockerId", blockerId);
            payload.put("blockedId", targetId);
            payload.put("blockedAt", now);
            outboxService.enqueue("UserBlocked", blockerId, payload);
        }

        UUID low = UuidOrder.low(blockerId, targetId);
        UUID high = UuidOrder.high(blockerId, targetId);
        friendshipRepository.findByUserLowIdAndUserHighId(low, high).ifPresent(friendship -> {
            friendshipRepository.delete(friendship);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("friendshipId", friendship.getId());
            payload.put("userLowId", friendship.getUserLowId());
            payload.put("userHighId", friendship.getUserHighId());
            payload.put("removedAt", now);
            payload.put("reason", "BLOCKED");
            outboxService.enqueue("FriendshipRemoved", friendship.getId(), payload);
        });

        List<FollowRelationship> relationships = followRepository.findAllBetween(blockerId, targetId);
        for (FollowRelationship relationship : relationships) {
            followRepository.delete(relationship);
            if (relationship.getStatus() == FollowStatus.ACTIVE) {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("relationshipId", relationship.getId());
                payload.put("followerId", relationship.getFollowerId());
                payload.put("followeeId", relationship.getFolloweeId());
                payload.put("removedAt", now);
                payload.put("reason", "BLOCKED");
                outboxService.enqueue("FollowRemoved", relationship.getId(), payload);
            }
        }

        List<FriendRequest> pendingRequests =
                friendRequestRepository.findAllBetween(blockerId, targetId, FriendRequestStatus.PENDING);
        for (FriendRequest request : pendingRequests) {
            request.cancel(now);
            friendRequestRepository.save(request);
        }
    }

    @Transactional
    public void unblock(UUID targetId) {
        UUID blockerId = CurrentUser.requireId();
        if (blockerId.equals(targetId)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "SELF_ACTION_NOT_ALLOWED", "You cannot unblock yourself.");
        }
        userBlockRepository.findById(new UserBlockId(blockerId, targetId)).ifPresent(userBlockRepository::delete);
    }

    @Transactional(readOnly = true)
    public List<ConnectionResponse> listBlocks() {
        UUID blockerId = CurrentUser.requireId();
        return userBlockRepository.findByBlockerIdOrderByCreatedAtDesc(blockerId).stream()
                .map(block -> new ConnectionResponse(block.getBlockedId(), block.getCreatedAt()))
                .toList();
    }
}
