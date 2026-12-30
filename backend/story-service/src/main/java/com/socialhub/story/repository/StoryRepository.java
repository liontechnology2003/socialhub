package com.socialhub.story.repository;

import com.socialhub.story.domain.Story;
import com.socialhub.story.domain.StoryStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface StoryRepository extends JpaRepository<Story, UUID> {

    @Query("""
            select s from Story s
            where s.ownerId in :ownerIds
              and s.status = :status
              and s.expiresAt > :now
            order by s.createdAt desc, s.id desc
            """)
    List<Story> findActiveForOwners(Collection<UUID> ownerIds, StoryStatus status, Instant now);

    List<Story> findByMediaId(UUID mediaId);
}
