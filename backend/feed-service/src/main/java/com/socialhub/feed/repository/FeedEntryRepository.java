package com.socialhub.feed.repository;

import com.socialhub.feed.domain.FeedEntry;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface FeedEntryRepository extends JpaRepository<FeedEntry, UUID> {

    boolean existsByOwnerUserIdAndPostId(UUID ownerUserId, UUID postId);

    List<FeedEntry> findByPostId(UUID postId);

    List<FeedEntry> findByAuthorId(UUID authorId);

    @Query("""
            select f from FeedEntry f
            where f.ownerUserId = :ownerUserId
            order by f.postCreatedAt desc, f.id desc
            """)
    List<FeedEntry> findFirstPage(UUID ownerUserId, Pageable pageable);

    @Query("""
            select f from FeedEntry f
            where f.ownerUserId = :ownerUserId
              and (f.postCreatedAt < :beforeCreatedAt
                   or (f.postCreatedAt = :beforeCreatedAt and f.id < :beforeId))
            order by f.postCreatedAt desc, f.id desc
            """)
    List<FeedEntry> findPageBefore(
            UUID ownerUserId, Instant beforeCreatedAt, UUID beforeId, Pageable pageable);

    @Modifying
    @Query("delete from FeedEntry f where f.postId = :postId")
    void deleteByPostId(UUID postId);

    @Modifying
    @Query("delete from FeedEntry f where f.ownerUserId = :ownerUserId and f.authorId = :authorId")
    void deleteByOwnerUserIdAndAuthorId(UUID ownerUserId, UUID authorId);
}
