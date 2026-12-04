package com.example.notification.worker;

import java.time.Instant;
import java.util.UUID;

/** SQS message body published by registration-service. */
public record UserRegisteredEvent(UUID eventId, UUID userId, String email, String fullName, Instant timestamp) {
}
