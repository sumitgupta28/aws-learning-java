package com.example.redissentinel.pubsub.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;

@Component
@Slf4j
public  class RedisEventSubscriber implements MessageListener {

    public record ReceivedEvent(String channel, String message, Instant receivedAt) {}

    private final Deque<ReceivedEvent> recentEvents = new ConcurrentLinkedDeque<>();

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String channel = new String(message.getChannel(), StandardCharsets.UTF_8);
        String body = new String(message.getBody(), StandardCharsets.UTF_8);

        log.debug("[REDIS PUB/SUB] Channel: {} | Message: {}", channel, body);

        recentEvents.addFirst(new ReceivedEvent(channel, body, Instant.now()));
        while (recentEvents.size() > 50) {
            recentEvents.removeLast();
        }
    }

    public List<ReceivedEvent> getRecentEvents() {
        return List.copyOf(recentEvents);
    }
}