package com.example.gateway.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStaticMasterReplicaConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import io.lettuce.core.ReadFrom;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Base64;

/** Configures distributed Redis rate limiting and UserId key resolution. */
@Configuration
@EnableConfigurationProperties(RateLimiterConfig.RateLimitProperties.class)
public class RateLimiterConfig {

    /** Configuration properties used by the standardized 429 response. */
    @ConfigurationProperties(prefix = "gateway.rate-limit")
    public record RateLimitProperties(int replenishRate, int burstCapacity) {}

    /**
     * Resolves a stable bucket key from X-User-Id, JWT sub, or client IP.
     * @param objectMapper JSON parser for JWT payload inspection
     * @return gateway key resolver
     */
    @Bean
    public KeyResolver userKeyResolver(ObjectMapper objectMapper) {
        return exchange -> {
            String userId = exchange.getRequest().getHeaders().getFirst("X-User-Id");
            if (hasText(userId)) {
                return Mono.just("user:" + userId.trim());
            }

            String subject = jwtSubject(exchange.getRequest(), objectMapper);
            if (hasText(subject)) {
                return Mono.just("user:" + subject.trim());
            }

            InetSocketAddress remoteAddress = exchange.getRequest().getRemoteAddress();
            String address = remoteAddress == null ? "unknown" : remoteAddress.getAddress().getHostAddress();
            return Mono.just("ip:" + address);
        };
    }

    /**
     * Creates a Lettuce factory with primary writes and replica-preferred reads.
     * @param primaryHost Redis primary service hostname
     * @param primaryPort Redis primary port
     * @param replicaHost Redis replica service hostname
     * @param replicaPort Redis replica port
     * @param password Redis password
     * @param timeoutSeconds Redis command timeout
     * @return reactive Lettuce connection factory
     */
    @Bean
    public LettuceConnectionFactory redisConnectionFactory(
            @Value("${REDIS_PRIMARY_HOST:127.0.0.1}") String primaryHost,
            @Value("${REDIS_PRIMARY_PORT:6379}") int primaryPort,
            @Value("${REDIS_REPLICA_HOST:127.0.0.1}") String replicaHost,
            @Value("${REDIS_REPLICA_PORT:6380}") int replicaPort,
            @Value("${REDIS_PASSWORD:gateway-secret}") String password,
            @Value("${REDIS_COMMAND_TIMEOUT_SECONDS:2}") int timeoutSeconds) {

        RedisStaticMasterReplicaConfiguration configuration =
                new RedisStaticMasterReplicaConfiguration(primaryHost, primaryPort);
        configuration.addNode(replicaHost, replicaPort);
        if (hasText(password)) {
            configuration.setPassword(RedisPassword.of(password));
        }

        LettuceClientConfiguration clientConfiguration = LettuceClientConfiguration.builder()
                .readFrom(ReadFrom.REPLICA_PREFERRED)
                .commandTimeout(Duration.ofSeconds(timeoutSeconds))
                .shutdownTimeout(Duration.ofMillis(100))
                .build();

        return new LettuceConnectionFactory(configuration, clientConfiguration);
    }

    private String jwtSubject(ServerHttpRequest request, ObjectMapper objectMapper) {
        String authorization = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (!hasText(authorization) || !authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }

        String[] parts = authorization.substring(7).trim().split("\\.");
        if (parts.length < 2) {
            return null;
        }

        try {
            byte[] payload = Base64.getUrlDecoder().decode(parts[1]);
            JsonNode claims = objectMapper.readTree(payload);
            JsonNode subject = claims.get("sub");
            return subject == null || subject.isNull() ? null : subject.asText();
        } catch (Exception ignored) {
            return null;
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
