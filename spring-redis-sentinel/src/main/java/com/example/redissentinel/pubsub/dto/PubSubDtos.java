package com.example.redissentinel.pubsub.dto;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public final class PubSubDtos {
    private PubSubDtos() {
    }

    public record PublishRequest(
            @NotBlank(message = "channel is required") String channel,
            @NotBlank(message = "message is required") String message) {
    }

    public record PublishResponse(String channel, String message, long subscribersNotified) {
    }

    public record ReceivedEvent(String channel, String message, Instant receivedAt) {
    }
}
