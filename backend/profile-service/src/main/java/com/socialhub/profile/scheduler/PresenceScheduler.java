package com.socialhub.profile.scheduler;

import com.socialhub.profile.service.ProfileService;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically marks users as offline if they have been online for longer than
 * the configured threshold without a heartbeat. This handles cases where a
 * messaging-service instance crashes and users remain stuck as "online".
 */
@Component
@EnableScheduling
@ConditionalOnProperty(prefix = "socialhub.presence", name = "stale-cleanup-enabled", havingValue = "true", matchIfMissing = true)
public class PresenceScheduler {

    private static final Logger log = LoggerFactory.getLogger(PresenceScheduler.class);

    private final ProfileService profileService;
    private final Duration staleThreshold;

    public PresenceScheduler(ProfileService profileService,
                             @org.springframework.beans.factory.annotation.Value("${socialhub.presence.stale-threshold-seconds:90}") int staleThresholdSeconds) {
        this.profileService = profileService;
        this.staleThreshold = Duration.ofSeconds(staleThresholdSeconds);
    }

    @Scheduled(fixedDelayString = "${socialhub.presence.cleanup-interval-seconds:60}000")
    public void cleanupStalePresence() {
        Instant threshold = Instant.now().minus(staleThreshold);
        profileService.markStaleUsersOffline(threshold);
        log.debug("Cleaned up stale presence older than {}", threshold);
    }
}