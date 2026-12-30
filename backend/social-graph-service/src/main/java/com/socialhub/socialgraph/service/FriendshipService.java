package com.socialhub.socialgraph.service;

import com.socialhub.platform.common.outbox.OutboxService;
import com.socialhub.platform.common.security.CurrentUser;
import com.socialhub.platform.common.web.ApiException;
import com.socialhub.socialgraph.domain.FriendRequest;
import com.socialhub.socialgraph.domain.FriendRequestStatus;
import com.socialhub.socialgraph.domain.Friendship;
import com.socialhub.socialgraph.repository.FriendRequestRepository;
import com.socialhub.socialgraph.repository.FriendshipRepository;
import com.socialhub.socialgraph.repository.UserBlockRepository;
import com.socialhub.socialgraph.web.dto.FriendRequestResponse;
import com.socialhub.socialgraph.web.dto.FriendshipResponse;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FriendshipService {

    private final FriendRequestRepository friendRequestRepository;
    private final FriendshipRepository friendshipRepository;
    private final UserBlockRepository userBlockRepository;
    private final OutboxService outboxService;

    public FriendshipService(
            FriendRequestRepository friendRequestRepository,
            FriendshipRepository friendshipRepository,
            UserBlockRepository userBlockRepository,
            OutboxService outboxService) {
        this.friendRequestRepository = friendRequestRepository;
        this.friendshipRepository = friendshipRepository;
        this.userBlockRepository = userBlockRepository;
        this.outboxService = outboxService;
    }

    @Transactional
    public FriendRequestResponse sendFriendRequest(UUID recipientId) {
        UUID senderId = CurrentUser.requireId();
        requireNotSelf(senderId, recipientId, "You cannot send a friend request to yourself.");
        requireNotBlocked(senderId, recipientId);
        if (findFriendship(senderId, recipientId).isPresent()) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "ALREADY_FRIENDS", "You are already friends with this user.");
        }
        if (!friendRequestRepository
                .findAllBetween(senderId, recipientId, FriendRequestStatus.PENDING)
                .isEmpty()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "FRIEND_REQUEST_ALREADY_PENDING",
                    "A pending friend request already exists between these users.");
        }

        Instant now = Instant.now();
        FriendRequest request = new FriendRequest(UUID.randomUUID(), senderId, recipientId, now);
        try {
            friendRequestRepository.saveAndFlush(request);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "FRIEND_REQUEST_ALREADY_PENDING",
                    "A pending friend request already exists between these users.");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("requestId", request.getId());
        payload.put("senderId", senderId);
        payload.put("recipientId", recipientId);
        payload.put("createdAt", now);
        outboxService.enqueue("FriendRequestCreated", request.getId(), payload);
        return FriendRequestResponse.from(request);
    }

    @Transactional(readOnly = true)
    public List<FriendRequestResponse> listFriendRequests(String direction, FriendRequestStatus status) {
        UUID userId = CurrentUser.requireId();
        FriendRequestStatus filter = status == null ? FriendRequestStatus.PENDING : status;
        List<FriendRequest> requests = switch (direction == null ? "incoming" : direction.toLowerCase()) {
            case "incoming" -> friendRequestRepository.findByRecipientIdAndStatusOrderByCreatedAtDesc(userId, filter);
            case "outgoing" -> friendRequestRepository.findBySenderIdAndStatusOrderByCreatedAtDesc(userId, filter);
            case "all" -> {
                var incoming = friendRequestRepository.findByRecipientIdAndStatusOrderByCreatedAtDesc(userId, filter);
                var outgoing = friendRequestRepository.findBySenderIdAndStatusOrderByCreatedAtDesc(userId, filter);
                var combined = new java.util.ArrayList<>(incoming);
                combined.addAll(outgoing);
                combined.sort(java.util.Comparator.comparing(FriendRequest::getCreatedAt).reversed());
                yield combined;
            }
            default -> throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REQUEST",
                    "direction must be incoming, outgoing or all.");
        };
        return requests.stream().map(FriendRequestResponse::from).toList();
    }

    @Transactional
    public FriendshipResponse acceptFriendRequest(UUID requestId) {
        UUID callerId = CurrentUser.requireId();
        FriendRequest request = requireRequest(requestId);
        if (!request.getRecipientId().equals(callerId)) {
            throw forbidden("Only the recipient can accept this friend request.");
        }
        if (request.getStatus() != FriendRequestStatus.PENDING) {
            throw notPending();
        }
        requireNotBlocked(request.getSenderId(), request.getRecipientId());

        Instant now = Instant.now();
        request.accept(now);
        friendRequestRepository.save(request);

        Friendship friendship = findFriendship(request.getSenderId(), request.getRecipientId())
                .orElse(null);
        if (friendship == null) {
            friendship = Friendship.between(
                    UUID.randomUUID(), request.getSenderId(), request.getRecipientId(), now);
            friendshipRepository.saveAndFlush(friendship);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("friendshipId", friendship.getId());
            payload.put("userLowId", friendship.getUserLowId());
            payload.put("userHighId", friendship.getUserHighId());
            payload.put("createdAt", now);
            outboxService.enqueue("FriendshipEstablished", friendship.getId(), payload);
        }
        return new FriendshipResponse(friendship.getId(), friendship.otherUser(callerId), friendship.getCreatedAt());
    }

    @Transactional
    public void rejectFriendRequest(UUID requestId) {
        UUID callerId = CurrentUser.requireId();
        FriendRequest request = requireRequest(requestId);
        if (!request.getRecipientId().equals(callerId)) {
            throw forbidden("Only the recipient can reject this friend request.");
        }
        if (request.getStatus() != FriendRequestStatus.PENDING) {
            throw notPending();
        }
        request.reject(Instant.now());
        friendRequestRepository.save(request);
    }

    @Transactional
    public void cancelFriendRequest(UUID requestId) {
        UUID callerId = CurrentUser.requireId();
        FriendRequest request = requireRequest(requestId);
        if (!request.getSenderId().equals(callerId)) {
            throw forbidden("Only the sender can cancel this friend request.");
        }
        if (request.getStatus() != FriendRequestStatus.PENDING) {
            throw notPending();
        }
        request.cancel(Instant.now());
        friendRequestRepository.save(request);
    }

    @Transactional
    public void removeFriend(UUID friendId) {
        UUID callerId = CurrentUser.requireId();
        requireNotSelf(callerId, friendId, "You cannot remove yourself as a friend.");
        Friendship friendship = findFriendship(callerId, friendId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "FRIENDSHIP_NOT_FOUND", "This friendship does not exist."));
        friendshipRepository.delete(friendship);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("friendshipId", friendship.getId());
        payload.put("userLowId", friendship.getUserLowId());
        payload.put("userHighId", friendship.getUserHighId());
        payload.put("removedAt", Instant.now());
        outboxService.enqueue("FriendshipRemoved", friendship.getId(), payload);
    }

    @Transactional(readOnly = true)
    public List<FriendshipResponse> listFriends() {
        UUID callerId = CurrentUser.requireId();
        return friendshipRepository.findAllForUser(callerId).stream()
                .map(friendship -> new FriendshipResponse(
                        friendship.getId(), friendship.otherUser(callerId), friendship.getCreatedAt()))
                .toList();
    }

    private java.util.Optional<Friendship> findFriendship(UUID first, UUID second) {
        UUID low = first.compareTo(second) < 0 ? first : second;
        UUID high = first.compareTo(second) < 0 ? second : first;
        return friendshipRepository.findByUserLowIdAndUserHighId(low, high);
    }

    private FriendRequest requireRequest(UUID requestId) {
        return friendRequestRepository
                .findById(requestId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "FRIEND_REQUEST_NOT_FOUND", "The friend request does not exist."));
    }

    private void requireNotBlocked(UUID first, UUID second) {
        if (userBlockRepository.countBetween(first, second) > 0) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "USER_BLOCKED",
                    "A block prevents this interaction between the users.");
        }
    }

    private static void requireNotSelf(UUID callerId, UUID targetId, String message) {
        if (callerId.equals(targetId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SELF_ACTION_NOT_ALLOWED", message);
        }
    }

    private static ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }

    private static ApiException notPending() {
        return new ApiException(
                HttpStatus.CONFLICT, "FRIEND_REQUEST_NOT_PENDING", "The friend request is no longer pending.");
    }
}
