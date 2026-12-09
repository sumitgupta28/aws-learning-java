package com.example.gateway.exception;

import com.example.gateway.config.RateLimiterConfig.RateLimitProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import org.reactivestreams.Publisher;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/** Converts gateway 429 responses into one standardized JSON payload. */
@Component
public class TooManyRequestsFilter implements GlobalFilter, Ordered {
    private final ObjectMapper objectMapper;
    private final RateLimitProperties rateLimitProperties;

    /** Creates the filter. */
    public TooManyRequestsFilter(ObjectMapper objectMapper, RateLimitProperties rateLimitProperties) {
        this.objectMapper = objectMapper;
        this.rateLimitProperties = rateLimitProperties;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpResponseDecorator decorated = new ServerHttpResponseDecorator(exchange.getResponse()) {
            @Override
            public Mono<Void> writeWith(Publisher<? extends DataBuffer> body) {
                if (getStatusCode() != null
                        && getStatusCode().value() == HttpStatus.TOO_MANY_REQUESTS.value()) {
                    return writeJson(this, exchange);
                }
                return super.writeWith(body);
            }

            @Override
            public Mono<Void> setComplete() {
                if (getStatusCode() != null
                        && getStatusCode().value() == HttpStatus.TOO_MANY_REQUESTS.value()) {
                    return writeJson(this, exchange);
                }
                return super.setComplete();
            }
        };

        return chain.filter(exchange.mutate().response(decorated).build());
    }

    private Mono<Void> writeJson(ServerHttpResponseDecorator response, ServerWebExchange exchange) {
        HttpHeaders headers = response.getHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-RateLimit-Remaining", "0");
        headers.set("X-RateLimit-Replenish-Rate", String.valueOf(rateLimitProperties.replenishRate()));
        headers.set("X-RateLimit-Burst-Capacity", String.valueOf(rateLimitProperties.burstCapacity()));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("timestamp", Instant.now().toString());
        payload.put("status", 429);
        payload.put("error", "Too Many Requests");
        payload.put("message", "Rate limit exceeded. Retry after the token bucket replenishes.");
        payload.put("path", exchange.getRequest().getURI().getPath());

        try {
            byte[] bytes = objectMapper.writeValueAsBytes(payload);
            headers.setContentLength(bytes.length);
            DataBufferFactory bufferFactory = response.bufferFactory();
            return response.getDelegate().writeWith(Mono.just(bufferFactory.wrap(bytes)));
        } catch (JsonProcessingException exception) {
            return Mono.error(exception);
        }
    }


    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
