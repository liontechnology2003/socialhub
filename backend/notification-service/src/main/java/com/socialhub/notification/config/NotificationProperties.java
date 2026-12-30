package com.socialhub.notification.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "socialhub.notification")
public record NotificationProperties(
        Integer defaultPageSize,
        Integer maxPageSize,
        Duration ttl) {

    public NotificationProperties {
        if (defaultPageSize == null || defaultPageSize <= 0) {
            defaultPageSize = 20;
        }
        if (maxPageSize == null || maxPageSize <= 0) {
            maxPageSize = 100;
        }
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            ttl = Duration.ofDays(30);
        }
    }
}
