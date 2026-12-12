package com.example.paginationlab.service;

import com.example.paginationlab.dto.CursorPayload;
import com.example.paginationlab.dto.GraphqlCursorPayload;
import com.example.paginationlab.exceptions.InvalidCursorException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Unit tests for cursor serialization and integrity validation. */
class CursorCodecTest {

    private CursorCodec cursorCodec;

    @BeforeEach
    void setUp() {
        final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
        cursorCodec = new CursorCodec(objectMapper, "test-secret");
    }

    @Test
    void roundTripsCursorPayload() {
        final Instant createdAt = Instant.parse("2026-01-01T12:00:00Z");

        final String token = cursorCodec.encode(createdAt, 42L, "NEXT");
        final CursorPayload decoded = cursorCodec.decode(token);

        assertEquals(createdAt, decoded.createdAt());
        assertEquals(42L, decoded.id());
        assertEquals("NEXT", decoded.direction());
    }

    @Test
    void roundTripsSortAwareGraphqlCursor() {
        final GraphqlCursorPayload payload = new GraphqlCursorPayload("AMOUNT", "ASC", "42.10", 81L);

        final GraphqlCursorPayload decoded = cursorCodec.decodeGraphql(cursorCodec.encodeGraphql(payload));

        assertEquals(payload, decoded);
    }

    @Test
    void rejectsTamperedSignature() {
        final String token = cursorCodec.encode(Instant.now(), 42L, "NEXT");
        final String tampered = token.substring(0, token.length() - 1) + "x";

        assertThrows(InvalidCursorException.class, () -> cursorCodec.decode(tampered));
    }
}
