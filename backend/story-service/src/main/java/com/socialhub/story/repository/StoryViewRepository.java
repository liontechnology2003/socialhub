package com.socialhub.story.repository;

import com.socialhub.story.domain.StoryView;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoryViewRepository extends JpaRepository<StoryView, UUID> {

    Optional<StoryView> findByStoryIdAndViewerId(UUID storyId, UUID viewerId);

    boolean existsByStoryIdAndViewerId(UUID storyId, UUID viewerId);

    long countByStoryId(UUID storyId);
}
