package com.example.redissentinel.pubsub.service;

import com.example.redissentinel.pubsub.dto.PubSubDtos;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@Slf4j
public class PubSubService {
    private final StringRedisTemplate redis;
    private final RedisEventSubscriber subscriber;

    public PubSubService(StringRedisTemplate redis, RedisEventSubscriber subscriber) {
        this.redis = redis;
        this.subscriber = subscriber;
    }

    public PubSubDtos.PublishResponse publish(PubSubDtos.PublishRequest request) {
        log.debug("Publishing Redis event to channel {}", request.channel());
        Long receivers = redis.convertAndSend(request.channel(), request.message());
        return new PubSubDtos.PublishResponse(request.channel(), request.message(), receivers);
    }

    public List<RedisEventSubscriber.ReceivedEvent> recentMessages() {
        return subscriber.getRecentEvents();
    }
}
