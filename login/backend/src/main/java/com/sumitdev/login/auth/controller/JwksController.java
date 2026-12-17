package com.sumitdev.login.auth.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sumitdev.login.auth.config.JwtKeyPair;
import com.sumitdev.login.auth.dto.JwksResponse;
import com.sumitdev.login.auth.dto.RsaJsonWebKey;
import com.sumitdev.login.common.cache.NoOpSecurityStateCache;
import com.sumitdev.login.common.cache.SecurityStateCache;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

/** Exposes the public key used to verify JWT access tokens. */
@RestController
public class JwksController {
    private final JwtKeyPair keyPair;
    private final SecurityStateCache securityStateCache;
    private final ObjectMapper objectMapper;

    /**
     * Creates the public-key controller with the configured cache infrastructure.
     *
     * @param keyPair configured RSA key pair
     * @param securityStateCache JWKS cache
     * @param objectMapper JSON serializer
     */
    @Autowired
    public JwksController(JwtKeyPair keyPair, SecurityStateCache securityStateCache, ObjectMapper objectMapper) {
        this.keyPair = keyPair;
        this.securityStateCache = securityStateCache;
        this.objectMapper = objectMapper;
    }

    /**
     * Creates a cache-free controller for focused tests and standalone use.
     *
     * @param keyPair configured RSA key pair
     */
    public JwksController(JwtKeyPair keyPair) {
        this(keyPair, new NoOpSecurityStateCache(), new ObjectMapper());
    }

    /**
     * Returns the service JSON Web Key Set.
     *
     * @return RFC 7517 public verification key data
     */
    @Operation(summary = "Get JWT verification keys")
    @ApiResponse(responseCode = "200", description = "Public signing keys")
    @GetMapping("/.well-known/jwks.json")
    public ResponseEntity<String> keys() {
        String source = serializeCurrentJwks();
        Optional<String> cachedPayload = securityStateCache.findJwksPayload();
        if (cachedPayload.filter(source::equals).isEmpty()) {
            securityStateCache.putJwksPayload(source);
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(source);
    }

    private String serializeCurrentJwks() {
        try {
            return objectMapper.writeValueAsString(JwksResponse.of(RsaJsonWebKey.from(keyPair)));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize JWKS response", exception);
        }
    }
}
