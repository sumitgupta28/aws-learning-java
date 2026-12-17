package com.sumitdev.login.common.cache.redis;

import com.sumitdev.login.common.cache.CacheProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/** Creates Lettuce infrastructure from the application cache configuration. */
@Configuration
@ConditionalOnProperty(name = "app.cache.mode", havingValue = "redis")
public class RedisCacheConfiguration {

    /**
     * Creates the Redis connection factory.
     *
     * @param properties cache settings
     * @return configured Lettuce connection factory
     */
    @Bean
    public LettuceConnectionFactory cacheRedisConnectionFactory(CacheProperties properties) {
        CacheProperties.Redis redis = properties.redis();
        RedisStandaloneConfiguration server = new RedisStandaloneConfiguration(redis.host(), redis.port());
        server.setDatabase(redis.database());
        if (redis.username() != null && !redis.username().isBlank()) {
            server.setUsername(redis.username());
        }
        if (redis.password() != null && !redis.password().isBlank()) {
            server.setPassword(RedisPassword.of(redis.password()));
        }
        LettuceClientConfiguration client = LettuceClientConfiguration.builder()
                .commandTimeout(redis.commandTimeout())
                .build();
        return new LettuceConnectionFactory(server, client);
    }

    /**
     * Creates a string-oriented Redis template for cache payloads and counters.
     *
     * @param connectionFactory Lettuce connection factory
     * @return Redis string template
     */
    @Bean
    public StringRedisTemplate cacheRedisTemplate(LettuceConnectionFactory connectionFactory) {
        return new StringRedisTemplate(connectionFactory);
    }
}
