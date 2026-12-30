package com.socialhub.media.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "socialhub.media")
public record MediaProperties(
        @DefaultValue("5242880") long maxSizeBytes,
        @DefaultValue("6000") int maxDimension,
        @DefaultValue("PT10M") Duration uploadUrlTtl,
        @DefaultValue("PT10M") Duration downloadUrlTtl) {}
