package com.socialhub.media.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "socialhub.storage")
public record StorageProperties(
        @DefaultValue("http://localhost:9000") String endpoint,
        @DefaultValue("http://localhost:9000") String publicEndpoint,
        @DefaultValue("socialhub_minio") String accessKey,
        @DefaultValue("socialhub_minio_dev_password") String secretKey,
        @DefaultValue("socialhub-media") String bucket,
        @DefaultValue("us-east-1") String region) {}
