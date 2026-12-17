package com.sumitdev.login.auth.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sumitdev.login.auth.config.AuthProperties;
import com.sumitdev.login.auth.config.JwtKeyConfiguration;
import com.sumitdev.login.auth.config.JwtKeyPair;
import com.sumitdev.login.auth.service.JwtService;
import com.sumitdev.login.common.cache.SecurityStateCache;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

class JwksControllerTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-02-03T04:05:06Z"), ZoneOffset.UTC);
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void exposesRsaPublicKeyThatVerifiesIssuedToken() throws Exception {
        AuthProperties properties = new AuthProperties(null, null, "external-verifier-key",
                Duration.ofMinutes(15), Duration.ofDays(7), "refresh_token", "test-issuer");
        JwtKeyPair keyPair = new JwtKeyConfiguration().jwtKeyPair(properties);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new JwksController(keyPair)).build();
        String token = new JwtService(properties, CLOCK, keyPair).issue(UUID.randomUUID(), "CA");

        String response = mockMvc.perform(get("/.well-known/jwks.json"))
                .andReturn().getResponse().getContentAsString();
        JsonNode jwk = objectMapper.readTree(response).path("keys").get(0);
        RSAPublicKey publicKey = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(
                new RSAPublicKeySpec(unsignedInteger(jwk.path("n").asText()),
                        unsignedInteger(jwk.path("e").asText())));

        assertThat(jwk.path("kty").asText()).isEqualTo("RSA");
        assertThat(jwk.path("kid").asText()).isEqualTo("external-verifier-key");
        assertThat(jwk.path("use").asText()).isEqualTo("sig");
        assertThat(jwk.path("alg").asText()).isEqualTo("RS256");
        assertThat(jwk.has("d")).isFalse();
        assertThat(Jwts.parser().verifyWith(publicKey)
                .clock(() -> Date.from(CLOCK.instant()))
                .build()
                .parseSignedClaims(token).getPayload().get("region", String.class)).isEqualTo("CA");
    }

    @Test
    void replacesStaleCachedJwksWithCurrentPublicKey() throws Exception {
        AuthProperties properties = new AuthProperties(null, null, "rotated-key",
                Duration.ofMinutes(15), Duration.ofDays(7), "refresh_token", "test-issuer");
        JwtKeyPair keyPair = new JwtKeyConfiguration().jwtKeyPair(properties);
        SecurityStateCache cache = mock(SecurityStateCache.class);
        when(cache.findJwksPayload()).thenReturn(java.util.Optional.of("{\"keys\":[]}"));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                new JwksController(keyPair, cache, objectMapper)).build();

        String response = mockMvc.perform(get("/.well-known/jwks.json"))
                .andReturn().getResponse().getContentAsString();

        assertThat(objectMapper.readTree(response).path("keys").get(0).path("kid").asText())
                .isEqualTo("rotated-key");
        verify(cache).putJwksPayload(contains("rotated-key"));
    }

    private static BigInteger unsignedInteger(String value) {
        return new BigInteger(1, Base64.getUrlDecoder().decode(value));
    }
}
