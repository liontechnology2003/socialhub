package com.socialhub.platform.common.security;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "socialhub.security")
public record JwtProperties(
        String secret,
        String issuer,
        String audience,
        Duration accessTokenTtl,
        List<String> publicPaths) {

    public JwtProperties {
        if (issuer == null || issuer.isBlank()) {
            issuer = "socialhub-auth";
        }
        if (audience == null || audience.isBlank()) {
            audience = "socialhub-api";
        }
        if (accessTokenTtl == null) {
            accessTokenTtl = Duration.ofMinutes(15);
        }
        if (publicPaths == null) {
            publicPaths = List.of();
        }
    }
}
