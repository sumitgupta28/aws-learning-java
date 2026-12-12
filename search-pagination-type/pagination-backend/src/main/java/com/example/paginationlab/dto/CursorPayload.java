package com.example.paginationlab.dto;

import java.time.Instant;

/**
 * Decoded cursor payload. A cursor containing this payload is authenticated by an HMAC signature.
 */
public record CursorPayload(Instant createdAt, Long id, String direction) {
}
