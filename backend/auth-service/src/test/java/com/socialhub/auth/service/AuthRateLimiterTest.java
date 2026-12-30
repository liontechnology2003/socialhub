package com.socialhub.auth.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.socialhub.auth.config.AuthProperties;
import com.socialhub.platform.common.web.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class AuthRateLimiterTest {

    @Test
    void blocksRequestsAboveConfiguredLimit() {
        AuthProperties properties = new AuthProperties();
        properties.getRateLimit().setMaxRequests(2);
        properties.getRateLimit().setWindowSeconds(60);
        AuthRateLimiter limiter = new AuthRateLimiter(properties);

        assertThatCode(() -> limiter.check("login", "127.0.0.1")).doesNotThrowAnyException();
        assertThatCode(() -> limiter.check("login", "127.0.0.1")).doesNotThrowAnyException();
        assertThatThrownBy(() -> limiter.check("login", "127.0.0.1"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    org.assertj.core.api.Assertions.assertThat(api.getStatus())
                            .isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    org.assertj.core.api.Assertions.assertThat(api.getCode())
                            .isEqualTo("RATE_LIMIT_EXCEEDED");
                });
        // Separate action keys are counted independently.
        assertThatCode(() -> limiter.check("register", "127.0.0.1")).doesNotThrowAnyException();
    }

    @Test
    void disabledLimiterNeverBlocks() {
        AuthProperties properties = new AuthProperties();
        properties.getRateLimit().setEnabled(false);
        AuthRateLimiter limiter = new AuthRateLimiter(properties);
        for (int i = 0; i < 100; i++) {
            limiter.check("login", "127.0.0.1");
        }
    }
}
