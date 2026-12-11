package com.example.sharding.config;

import com.example.sharding.topology.ShardTopologyManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/** Registers the shard topology Redis Pub/Sub listener. */
@Configuration
public class RedisPubSubConfig {

    /**
     * Creates the listener container subscribed to topology updates.
     *
     * @param connectionFactory Redis connection factory
     * @param topologyManager topology event listener
     * @return configured message listener
     */
    @Bean
    public RedisMessageListenerContainer redisMessageListenerContainer(
            final RedisConnectionFactory connectionFactory,
            final ShardTopologyManager topologyManager) {
        final RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(topologyManager, new ChannelTopic(ShardTopologyManager.CHANNEL));
        return container;
    }
}
