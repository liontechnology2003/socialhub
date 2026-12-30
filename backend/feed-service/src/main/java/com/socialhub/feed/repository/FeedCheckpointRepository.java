package com.socialhub.feed.repository;

import com.socialhub.feed.domain.FeedCheckpoint;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeedCheckpointRepository extends JpaRepository<FeedCheckpoint, UUID> {}
