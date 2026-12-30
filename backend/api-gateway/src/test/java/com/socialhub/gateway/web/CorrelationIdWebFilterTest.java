package com.socialhub.gateway.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

class CorrelationIdWebFilterTest {

    private final CorrelationIdWebFilter filter = new CorrelationIdWebFilter();

    @Test
    void propagatesValidIncomingCorrelationIdToDownstreamRequestAndResponse() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/feed")
                        .header(CorrelationIdWebFilter.HEADER_NAME, "trace-123")
                        .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = currentExchange -> {
            forwarded.set(currentExchange);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(forwarded.get().getRequest().getHeaders().getFirst(CorrelationIdWebFilter.HEADER_NAME))
                .isEqualTo("trace-123");
        assertThat(exchange.getResponse().getHeaders().getFirst(CorrelationIdWebFilter.HEADER_NAME))
                .isEqualTo("trace-123");
    }

    @Test
    void generatesCorrelationIdWhenMissingOrInvalid() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/feed")
                        .header(CorrelationIdWebFilter.HEADER_NAME, "not valid!")
                        .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = currentExchange -> {
            forwarded.set(currentExchange);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        String generated = exchange.getResponse().getHeaders().getFirst(CorrelationIdWebFilter.HEADER_NAME);
        assertThat(generated).isNotBlank().doesNotContain(" ");
        assertThat(forwarded.get().getRequest().getHeaders().getFirst(CorrelationIdWebFilter.HEADER_NAME))
                .isEqualTo(generated);
    }
}
