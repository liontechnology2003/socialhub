package com.socialhub.feed.repository;

import com.socialhub.feed.domain.FeedEdge;
import com.socialhub.feed.domain.RelationType;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface FeedEdgeRepository extends JpaRepository<FeedEdge, UUID> {

    boolean existsByOwnerUserIdAndAuthorIdAndRelationType(
            UUID ownerUserId, UUID authorId, RelationType relationType);

    boolean existsByOwnerUserIdAndAuthorId(UUID ownerUserId, UUID authorId);

    List<FeedEdge> findByAuthorId(UUID authorId);

    @Modifying
    @Query("""
            delete from FeedEdge e
            where e.ownerUserId = :ownerUserId and e.authorId = :authorId and e.relationType = :type
            """)
    void deleteEdge(UUID ownerUserId, UUID authorId, RelationType type);

    @Modifying
    @Query("delete from FeedEdge e where e.ownerUserId = :ownerUserId and e.authorId = :authorId")
    void deleteAllBetween(UUID ownerUserId, UUID authorId);
}
