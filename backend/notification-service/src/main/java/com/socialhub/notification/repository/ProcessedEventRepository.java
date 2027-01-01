package com.socialhub.notification.repository;

import com.socialhub.notification.domain.ProcessedEvent;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for idempotent event processing records. */
public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, UUID> {}
