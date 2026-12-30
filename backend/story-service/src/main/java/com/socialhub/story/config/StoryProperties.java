package com.socialhub.story.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "socialhub.story")
public record StoryProperties(Duration ttl, int maxCaptionLength) {

    public StoryProperties {
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            ttl = Duration.ofHours(24);
        }
        if (maxCaptionLength <= 0) {
            maxCaptionLength = 500;
        }
    }
}
