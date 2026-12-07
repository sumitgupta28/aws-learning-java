package com.example.redissentinel.pubsub.controller;

import com.example.redissentinel.pubsub.service.RedisEventSubscriber;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/pubsub")
@Slf4j
public class RedisPubSubController {

    private final StringRedisTemplate redis;
    private final RedisEventSubscriber subscriber;

    public RedisPubSubController(
            StringRedisTemplate redis,
            RedisEventSubscriber subscriber) {
        this.redis = redis;
        this.subscriber = subscriber;
    }

    public record PublishRequest(String channel, String message) {}

    @PostMapping("/publish")
    public ResponseEntity<?> publish(@RequestBody PublishRequest request) {
        if (request.channel() == null || request.message() == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "channel and message are required"));
        }
        log.debug("Received request to publish channel {} and message {}", request.channel(), request.message());
        // Returns the number of active subscribers that received the message
        Long receivers = redis.convertAndSend(request.channel(), request.message());

        return ResponseEntity.ok(Map.of(
                "channel", request.channel(),
                "message", request.message(),
                "subscribersNotified", receivers != null ? receivers : 0L
        ));
    }

    @GetMapping("/messages")
    public List<RedisEventSubscriber.ReceivedEvent> recentMessages() {
        return subscriber.getRecentEvents();
    }
}

