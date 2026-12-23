package com.payments.cqrs.query.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.payments.cqrs.query.exceptions.InvalidCursorException;
import com.payments.cqrs.query.model.PaymentCursor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentCursorCodecTest {

    private PaymentCursorCodec codec;

    @BeforeEach
    void setUp() {
        final ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        codec = new PaymentCursorCodec(objectMapper, "test-cursor-secret");
    }

    @Test
    void roundTripsMerchantBoundCursor() {
        final PaymentCursor cursor = new PaymentCursor(
                "merchant-42",
                Instant.parse("2026-12-23T16:00:00Z"),
                UUID.fromString("6be67282-0872-493a-b0dd-1f5cc2e1ab88"));

        final String encoded = codec.encode(cursor);

        assertThat(codec.decode(encoded, "merchant-42")).isEqualTo(cursor);
    }

    @Test
    void rejectsCursorForAnotherMerchant() {
        final PaymentCursor cursor = new PaymentCursor(
                "merchant-42",
                Instant.parse("2026-12-23T16:00:00Z"),
                UUID.fromString("6be67282-0872-493a-b0dd-1f5cc2e1ab88"));

        assertThatThrownBy(() -> codec.decode(codec.encode(cursor), "merchant-99"))
                .isInstanceOf(InvalidCursorException.class)
                .hasMessageContaining("merchant");
    }

    @Test
    void rejectsTamperedCursor() {
        final PaymentCursor cursor = new PaymentCursor(
                "merchant-42",
                Instant.parse("2026-12-23T16:00:00Z"),
                UUID.fromString("6be67282-0872-493a-b0dd-1f5cc2e1ab88"));
        final String encoded = codec.encode(cursor);
        final String[] segments = encoded.split("\\.");
        final String tampered = segments[0] + "A." + segments[1];

        assertThatThrownBy(() -> codec.decode(tampered, "merchant-42"))
                .isInstanceOf(InvalidCursorException.class);
    }
}
