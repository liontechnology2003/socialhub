package com.socialhub.socialgraph.repository;

import com.socialhub.socialgraph.domain.FollowRelationship;
import com.socialhub.socialgraph.domain.FollowStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FollowRelationshipRepository extends JpaRepository<FollowRelationship, UUID> {

    Optional<FollowRelationship> findByFollowerIdAndFolloweeId(UUID followerId, UUID followeeId);

    List<FollowRelationship> findByFolloweeIdAndStatusOrderByUpdatedAtDesc(
            UUID followeeId, FollowStatus status);

    List<FollowRelationship> findByFollowerIdAndStatusOrderByUpdatedAtDesc(
            UUID followerId, FollowStatus status);

    @Query("""
            select r from FollowRelationship r
            where (r.followerId = :first and r.followeeId = :second)
               or (r.followerId = :second and r.followeeId = :first)
            """)
    List<FollowRelationship> findAllBetween(UUID first, UUID second);
}
