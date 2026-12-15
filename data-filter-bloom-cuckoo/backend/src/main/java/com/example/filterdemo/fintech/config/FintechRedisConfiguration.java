package com.example.filterdemo.fintech.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Configures the Redis connection used by the distributed fintech filter. */
@Configuration
public class FintechRedisConfiguration {

    /**
     * Creates a managed Redisson client.
     *
     * @param address Redis connection URI
     * @return the shared Redis client
     */
    @Bean(destroyMethod = "shutdown")
    public RedissonClient redissonClient(@Value("${app.fintech.redis-address}") final String address) {
        final Config config = new Config();
        config.useSingleServer().setAddress(address);
        return Redisson.create(config);
    }
}
