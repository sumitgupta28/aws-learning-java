package com.example.quickbite.util;

import java.security.SecureRandom;
import org.springframework.stereotype.Component;

/** Generates six-digit one-time codes. */
@Component
public class OtpGenerator {

    private final SecureRandom random = new SecureRandom();

    /**
     * Generates a zero-padded six-digit code.
     *
     * @return the code
     */
    public String sixDigits() {
        return String.format("%06d", random.nextInt(1_000_000));
    }
}
