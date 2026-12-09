package com.example.gateway.limiter;

import com.example.gateway.config.RateLimiterConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterConfigTest {

    @Test
    void usesUserHeaderAsRateLimitKey() {
        RateLimiterConfig config = new RateLimiterConfig();
        KeyResolver resolver = config.userKeyResolver(new ObjectMapper());
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/orders").header("X-User-Id", "customer-42").build());

        String key = resolver.resolve(exchange).block();

        assertThat(key).isEqualTo("user:customer-42");
    }

    @Test
    void fallsBackToClientAddress() {
        RateLimiterConfig config = new RateLimiterConfig();
        KeyResolver resolver = config.userKeyResolver(new ObjectMapper());
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/orders").remoteAddress(
                        new java.net.InetSocketAddress("127.0.0.1", 12345)).build());

        String key = resolver.resolve(exchange).block();

        assertThat(key).isEqualTo("ip:127.0.0.1");
    }
}
