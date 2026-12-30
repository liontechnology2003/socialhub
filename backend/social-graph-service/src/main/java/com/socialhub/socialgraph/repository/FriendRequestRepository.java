package com.socialhub.socialgraph.repository;

import com.socialhub.socialgraph.domain.FriendRequest;
import com.socialhub.socialgraph.domain.FriendRequestStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FriendRequestRepository extends JpaRepository<FriendRequest, UUID> {

    List<FriendRequest> findByRecipientIdAndStatusOrderByCreatedAtDesc(
            UUID recipientId, FriendRequestStatus status);

    List<FriendRequest> findBySenderIdAndStatusOrderByCreatedAtDesc(
            UUID senderId, FriendRequestStatus status);

    List<FriendRequest> findByRecipientIdOrderByCreatedAtDesc(UUID recipientId);

    List<FriendRequest> findBySenderIdOrderByCreatedAtDesc(UUID senderId);

    @Query("""
            select r from FriendRequest r
            where r.status = :status
              and ((r.senderId = :first and r.recipientId = :second)
                or (r.senderId = :second and r.recipientId = :first))
            """)
    List<FriendRequest> findAllBetween(
            @Param("first") UUID first, @Param("second") UUID second, @Param("status") FriendRequestStatus status);
}
