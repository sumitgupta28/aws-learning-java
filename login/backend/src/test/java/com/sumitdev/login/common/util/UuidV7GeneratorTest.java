package com.sumitdev.login.common.util;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class UuidV7GeneratorTest {
    @Test
    void generatesRfc9562UuidVersionSevenWithCurrentTimestamp() {
        Instant now = Instant.parse("2026-01-02T03:04:05.678Z");
        UuidV7Generator generator = new UuidV7Generator(Clock.fixed(now, ZoneOffset.UTC));

        UUID id = generator.generate();

        assertThat(id.version()).isEqualTo(7);
        assertThat(id.variant()).isEqualTo(2);
        assertThat(id.getMostSignificantBits() >>> 16).isEqualTo(now.toEpochMilli());
    }
}
