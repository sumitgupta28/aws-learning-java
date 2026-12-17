package com.sumitdev.login.auth.config;

import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Objects;

/** RSA key material and stable identifier used for access-token signing. */
public record JwtKeyPair(RSAPrivateKey privateKey, RSAPublicKey publicKey, String keyId) {

    /**
     * Validates the configured signing-key material.
     *
     * @param privateKey RSA private signing key
     * @param publicKey RSA public verification key
     * @param keyId stable JWK and JWT header identifier
     */
    public JwtKeyPair {
        privateKey = Objects.requireNonNull(privateKey, "privateKey");
        publicKey = Objects.requireNonNull(publicKey, "publicKey");
        keyId = Objects.requireNonNull(keyId, "keyId");
        if (keyId.isBlank()) {
            throw new IllegalArgumentException("JWT key id must not be blank");
        }
    }
}
