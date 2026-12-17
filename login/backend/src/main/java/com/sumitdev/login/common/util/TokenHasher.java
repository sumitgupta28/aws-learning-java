package com.sumitdev.login.common.util;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Hashes opaque tokens before persistence. */
@Component
public class TokenHasher {

    /**
     * Creates a SHA-256 digest suitable for database lookup and storage.
     *
     * @param value opaque token value
     * @return lowercase hexadecimal digest
     */
    public String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
