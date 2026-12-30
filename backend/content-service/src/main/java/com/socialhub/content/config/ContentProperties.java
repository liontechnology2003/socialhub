package com.socialhub.content.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "socialhub.content")
public record ContentProperties(
        @DefaultValue("4") int maxMediaPerPost,
        @DefaultValue("2000") int maxBodyLength,
        @DefaultValue("50") int maxPageSize) {}
