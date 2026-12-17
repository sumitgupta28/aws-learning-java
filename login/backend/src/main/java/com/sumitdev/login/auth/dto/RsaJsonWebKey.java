package com.sumitdev.login.auth.dto;

import com.sumitdev.login.auth.config.JwtKeyPair;

import java.math.BigInteger;
import java.util.Base64;

/** RFC 7517 JSON Web Key representation for the service RSA public key. */
public record RsaJsonWebKey(
        String kty,
        String kid,
        String use,
        String alg,
        String n,
        String e
) {

    /**
     * Converts configured RSA public-key material to an RFC 7517 public JWK.
     *
     * @param keyPair configured JWT key pair
     * @return public RSA JWK
     */
    public static RsaJsonWebKey from(JwtKeyPair keyPair) {
        return new RsaJsonWebKey(
                "RSA",
                keyPair.keyId(),
                "sig",
                "RS256",
                encodeUnsigned(keyPair.publicKey().getModulus()),
                encodeUnsigned(keyPair.publicKey().getPublicExponent()));
    }

    private static String encodeUnsigned(BigInteger value) {
        byte[] bytes = value.toByteArray();
        int offset = bytes.length > 1 && bytes[0] == 0 ? 1 : 0;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                java.util.Arrays.copyOfRange(bytes, offset, bytes.length));
    }
}
