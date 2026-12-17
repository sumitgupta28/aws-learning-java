package com.sumitdev.login.auth.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtKeyConfigurationTest {

    @Test
    void loadsEscapedPemPrivateAndPublicKeys() {
        JwtKeyPair generated = new JwtKeyConfiguration().jwtKeyPair(properties(null, null));
        AuthProperties configured = properties(pem("PRIVATE KEY", generated.privateKey().getEncoded()),
                pem("PUBLIC KEY", generated.publicKey().getEncoded()));

        JwtKeyPair loaded = new JwtKeyConfiguration().jwtKeyPair(configured);

        assertThat(loaded.privateKey().getModulus()).isEqualTo(generated.privateKey().getModulus());
        assertThat(loaded.publicKey().getEncoded()).isEqualTo(generated.publicKey().getEncoded());
        assertThat(loaded.keyId()).isEqualTo("configured-key");
    }

    @Test
    void derivesPublicKeyWhenOnlyPrivatePemIsConfigured() {
        JwtKeyPair generated = new JwtKeyConfiguration().jwtKeyPair(properties(null, null));
        JwtKeyPair loaded = new JwtKeyConfiguration().jwtKeyPair(properties(
                pem("PRIVATE KEY", generated.privateKey().getEncoded()), null));

        assertThat(loaded.publicKey().getModulus()).isEqualTo(generated.publicKey().getModulus());
    }

    @Test
    void rejectsPublicKeyWithoutPrivateKey() {
        JwtKeyPair generated = new JwtKeyConfiguration().jwtKeyPair(properties(null, null));
        String publicPem = pem("PUBLIC KEY", generated.publicKey().getEncoded());

        assertThatThrownBy(() -> new JwtKeyConfiguration().jwtKeyPair(properties(null, publicPem)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("without a private signing key");
    }

    private static AuthProperties properties(String privateKey, String publicKey) {
        return new AuthProperties(privateKey, publicKey, "configured-key", Duration.ofMinutes(15),
                Duration.ofDays(7), "refresh_token", "test-issuer");
    }

    private static String pem(String type, byte[] encoded) {
        String body = Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(encoded);
        return "-----BEGIN " + type + "-----\\n" + body.replace("\n", "\\n")
                + "\\n-----END " + type + "-----";
    }
}
