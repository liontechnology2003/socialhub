package com.socialhub.group.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "socialhub.group")
public record GroupProperties(
        Integer defaultPageSize,
        Integer maxPageSize) {

    public GroupProperties {
        if (defaultPageSize == null || defaultPageSize <= 0) {
            defaultPageSize = 20;
        }
        if (maxPageSize == null || maxPageSize <= 0) {
            maxPageSize = 100;
        }
    }
}
