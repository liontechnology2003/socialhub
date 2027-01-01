package com.socialhub.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;

@SpringBootTest
class ApiGatewayApplicationTests {

    @Autowired
    private RouteLocator routeLocator;

    @Test
    void contextLoadsAndDefinesExpectedRoutes() {
        List<String> routeIds = routeLocator.getRoutes().map(Route::getId).collectList().block();

        assertThat(routeIds)
                .containsExactlyInAnyOrder(
                        "auth-service",
                        "profile-service",
                        "social-graph-service",
                        "media-service",
                        "content-service",
                        "feed-service",
                        "story-service",
                        "messaging-service",
                        "messaging-websocket",
                        "messaging-sockjs",
                        "notification-service",
                        "notification-websocket",
                        "notification-sockjs",
                        "group-service");
    }
}
