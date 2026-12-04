package com.example.registration.event;

import java.time.Instant;
import java.util.UUID;

/** SQS message body; the notification-worker has a matching record. */
public record UserRegisteredEvent(UUID eventId, UUID userId, String email, String fullName, Instant timestamp) {
}
