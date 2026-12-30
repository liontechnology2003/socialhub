package com.socialhub.socialgraph.web;

import com.socialhub.socialgraph.domain.FriendRequestStatus;
import com.socialhub.socialgraph.service.BlockService;
import com.socialhub.socialgraph.service.FollowService;
import com.socialhub.socialgraph.service.FriendshipService;
import com.socialhub.socialgraph.web.dto.ConnectionResponse;
import com.socialhub.socialgraph.web.dto.FollowRequestResponse;
import com.socialhub.socialgraph.web.dto.FollowResponse;
import com.socialhub.socialgraph.web.dto.FriendRequestResponse;
import com.socialhub.socialgraph.web.dto.FriendshipResponse;
import com.socialhub.socialgraph.web.dto.ListResponse;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class SocialGraphController {

    private final FriendshipService friendshipService;
    private final FollowService followService;
    private final BlockService blockService;

    public SocialGraphController(
            FriendshipService friendshipService, FollowService followService, BlockService blockService) {
        this.friendshipService = friendshipService;
        this.followService = followService;
        this.blockService = blockService;
    }

    // --- Friend requests & friendships -------------------------------------------

    @PostMapping("/users/{userId}/friend-requests")
    public ResponseEntity<FriendRequestResponse> sendFriendRequest(@PathVariable UUID userId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(friendshipService.sendFriendRequest(userId));
    }

    @GetMapping("/me/friend-requests")
    public ListResponse<FriendRequestResponse> listFriendRequests(
            @RequestParam(defaultValue = "incoming") String direction,
            @RequestParam(required = false) FriendRequestStatus status) {
        return new ListResponse<>(friendshipService.listFriendRequests(direction, status));
    }

    @PostMapping("/friend-requests/{requestId}/accept")
    public FriendshipResponse acceptFriendRequest(@PathVariable UUID requestId) {
        return friendshipService.acceptFriendRequest(requestId);
    }

    @PostMapping("/friend-requests/{requestId}/reject")
    public ResponseEntity<Void> rejectFriendRequest(@PathVariable UUID requestId) {
        friendshipService.rejectFriendRequest(requestId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/friend-requests/{requestId}")
    public ResponseEntity<Void> cancelFriendRequest(@PathVariable UUID requestId) {
        friendshipService.cancelFriendRequest(requestId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me/friends")
    public ListResponse<FriendshipResponse> listFriends() {
        return new ListResponse<>(friendshipService.listFriends());
    }

    @DeleteMapping("/me/friends/{userId}")
    public ResponseEntity<Void> removeFriend(@PathVariable UUID userId) {
        friendshipService.removeFriend(userId);
        return ResponseEntity.noContent().build();
    }

    // --- Following -----------------------------------------------------------------

    @PutMapping("/users/{userId}/follow")
    public FollowResponse follow(@PathVariable UUID userId) {
        return followService.follow(userId);
    }

    @DeleteMapping("/users/{userId}/follow")
    public ResponseEntity<Void> unfollow(@PathVariable UUID userId) {
        followService.unfollow(userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me/follow-requests")
    public ListResponse<FollowRequestResponse> listFollowRequests() {
        return new ListResponse<>(followService.listIncomingFollowRequests());
    }

    @PostMapping("/me/follow-requests/{relationshipId}/accept")
    public FollowResponse acceptFollowRequest(@PathVariable UUID relationshipId) {
        return followService.acceptFollowRequest(relationshipId);
    }

    @PostMapping("/me/follow-requests/{relationshipId}/reject")
    public ResponseEntity<Void> rejectFollowRequest(@PathVariable UUID relationshipId) {
        followService.rejectFollowRequest(relationshipId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me/followers")
    public ListResponse<ConnectionResponse> listFollowers() {
        return new ListResponse<>(followService.listFollowers());
    }

    @GetMapping("/me/following")
    public ListResponse<ConnectionResponse> listFollowing() {
        return new ListResponse<>(followService.listFollowing());
    }

    // --- Blocking ------------------------------------------------------------------

    @PutMapping("/users/{userId}/block")
    public ResponseEntity<Void> block(@PathVariable UUID userId) {
        blockService.block(userId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/users/{userId}/block")
    public ResponseEntity<Void> unblock(@PathVariable UUID userId) {
        blockService.unblock(userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me/blocks")
    public ListResponse<ConnectionResponse> listBlocks() {
        return new ListResponse<>(blockService.listBlocks());
    }
}
