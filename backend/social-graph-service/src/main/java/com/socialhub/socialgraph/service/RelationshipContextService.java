package com.socialhub.socialgraph.service;

import com.socialhub.socialgraph.domain.FollowRelationship;
import com.socialhub.socialgraph.domain.FollowStatus;
import com.socialhub.socialgraph.domain.UuidOrder;
import com.socialhub.socialgraph.repository.FollowRelationshipRepository;
import com.socialhub.socialgraph.repository.FriendshipRepository;
import com.socialhub.socialgraph.repository.UserBlockRepository;
import com.socialhub.socialgraph.web.dto.RelationshipContextResponse;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Answers relationship questions needed by other services for authorization. */
@Service
public class RelationshipContextService {

    private final FriendshipRepository friendshipRepository;
    private final FollowRelationshipRepository followRepository;
    private final UserBlockRepository userBlockRepository;

    public RelationshipContextService(
            FriendshipRepository friendshipRepository,
            FollowRelationshipRepository followRepository,
            UserBlockRepository userBlockRepository) {
        this.friendshipRepository = friendshipRepository;
        this.followRepository = followRepository;
        this.userBlockRepository = userBlockRepository;
    }

    @Transactional(readOnly = true)
    public RelationshipContextResponse contextBetween(UUID viewerId, UUID targetId) {
        if (viewerId.equals(targetId)) {
            return new RelationshipContextResponse(false, false, false, false);
        }
        boolean friend = friendshipRepository
                .findByUserLowIdAndUserHighId(UuidOrder.low(viewerId, targetId), UuidOrder.high(viewerId, targetId))
                .isPresent();
        boolean following = followRepository
                .findByFollowerIdAndFolloweeId(viewerId, targetId)
                .map(relationship -> relationship.getStatus() == FollowStatus.ACTIVE)
                .orElse(false);
        boolean followedBy = followRepository
                .findByFollowerIdAndFolloweeId(targetId, viewerId)
                .map(relationship -> relationship.getStatus() == FollowStatus.ACTIVE)
                .orElse(false);
        boolean blocked = userBlockRepository.countBetween(viewerId, targetId) > 0;
        return new RelationshipContextResponse(friend, following, followedBy, blocked);
    }
}
