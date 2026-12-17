package com.sumitdev.login.auth.dto;

import java.util.List;

/** RFC 7517 JSON Web Key Set response. */
public record JwksResponse(List<RsaJsonWebKey> keys) {

    /**
     * Creates a key set containing the configured signing key.
     *
     * @param key public JSON Web Key
     * @return JWKS response
     */
    public static JwksResponse of(RsaJsonWebKey key) {
        return new JwksResponse(List.of(key));
    }
}
