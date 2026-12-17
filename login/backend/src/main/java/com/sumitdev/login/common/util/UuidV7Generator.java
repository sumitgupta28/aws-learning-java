package com.sumitdev.login.common.util;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.UUID;

/** Generates RFC 9562 version 7 identifiers using the application clock. */
@Component
public class UuidV7Generator {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Clock clock;

    /**
     * Creates a UUIDv7 generator.
     *
     * @param clock clock used for the 48-bit Unix timestamp
     */
    public UuidV7Generator(Clock clock) {
        this.clock = clock;
    }

    /**
     * Generates a time-sortable UUIDv7.
     *
     * @return a newly generated UUIDv7
     */
    public UUID generate() {
        long unixMilliseconds = clock.millis();
        long mostSignificantBits = (unixMilliseconds & 0x0000_FFFF_FFFF_FFFFL) << 16;
        mostSignificantBits |= 0x7000L | (RANDOM.nextInt() & 0x0FFFL);
        long leastSignificantBits = (RANDOM.nextLong() & 0x3FFF_FFFF_FFFF_FFFFL) | 0x8000_0000_0000_0000L;
        return new UUID(mostSignificantBits, leastSignificantBits);
    }
}
