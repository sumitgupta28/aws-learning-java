package com.sumitdev.login.auth.config;

import org.bouncycastle.asn1.pkcs.RSAPrivateKey;
import org.bouncycastle.util.io.pem.PemObject;
import org.bouncycastle.util.io.pem.PemReader;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.io.StringReader;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPrivateCrtKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;

/** Loads or creates the in-process RSA key pair used for JWT signing. */
@Configuration
public class JwtKeyConfiguration {

    /**
     * Creates the singleton signing and verification key pair.
     *
     * @param properties authentication key settings
     * @return configured RSA key pair
     */
    @Bean
    public JwtKeyPair jwtKeyPair(AuthProperties properties) {
        try {
            java.security.interfaces.RSAPrivateKey privateKey;
            RSAPublicKey publicKey;
            if (isBlank(properties.jwtPrivateKey())) {
                if (!isBlank(properties.jwtPublicKey())) {
                    throw new IllegalStateException(
                            "JWT public key cannot be configured without a private signing key");
                }
                KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                generator.initialize(2048);
                java.security.KeyPair generated = generator.generateKeyPair();
                privateKey = (java.security.interfaces.RSAPrivateKey) generated.getPrivate();
                publicKey = (RSAPublicKey) generated.getPublic();
            } else {
                privateKey = parsePrivateKey(properties.jwtPrivateKey());
                publicKey = isBlank(properties.jwtPublicKey())
                        ? derivePublicKey(privateKey)
                        : parsePublicKey(properties.jwtPublicKey());
                RSAPublicKey derivedPublicKey = derivePublicKey(privateKey);
                if (!publicKey.getModulus().equals(derivedPublicKey.getModulus())
                        || !publicKey.getPublicExponent().equals(derivedPublicKey.getPublicExponent())) {
                    throw new IllegalStateException("Configured JWT public key does not match the private key");
                }
            }
            return new JwtKeyPair(privateKey, publicKey, properties.jwtKeyId());
        } catch (GeneralSecurityException | IOException exception) {
            throw new IllegalStateException("Unable to configure RSA JWT key pair", exception);
        }
    }

    private static java.security.interfaces.RSAPrivateKey parsePrivateKey(String pem)
            throws GeneralSecurityException, IOException {
        PemObject pemObject = readPem(pem);
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        if ("PRIVATE KEY".equals(pemObject.getType())) {
            return (java.security.interfaces.RSAPrivateKey) keyFactory.generatePrivate(
                    new PKCS8EncodedKeySpec(pemObject.getContent()));
        }
        if ("RSA PRIVATE KEY".equals(pemObject.getType())) {
            RSAPrivateKey key = RSAPrivateKey.getInstance(pemObject.getContent());
            return (java.security.interfaces.RSAPrivateKey) keyFactory.generatePrivate(new RSAPrivateCrtKeySpec(
                    key.getModulus(), key.getPublicExponent(), key.getPrivateExponent(),
                    key.getPrime1(), key.getPrime2(), key.getExponent1(), key.getExponent2(), key.getCoefficient()));
        }
        throw new IllegalArgumentException("JWT private key must be PKCS#8 or PKCS#1 PEM");
    }

    private static RSAPublicKey parsePublicKey(String pem) throws GeneralSecurityException, IOException {
        PemObject pemObject = readPem(pem);
        if (!"PUBLIC KEY".equals(pemObject.getType())) {
            throw new IllegalArgumentException("JWT public key must be X.509 PEM");
        }
        return (RSAPublicKey) KeyFactory.getInstance("RSA")
                .generatePublic(new X509EncodedKeySpec(pemObject.getContent()));
    }

    private static PemObject readPem(String pem) throws IOException {
        String normalized = pem.replace("\\n", "\n");
        try (PemReader reader = new PemReader(new StringReader(normalized))) {
            PemObject object = reader.readPemObject();
            if (object == null) {
                throw new IllegalArgumentException("Configured JWT key is not valid PEM");
            }
            return object;
        }
    }

    private static RSAPublicKey derivePublicKey(java.security.interfaces.RSAPrivateKey privateKey)
            throws GeneralSecurityException {
        if (!(privateKey instanceof RSAPrivateCrtKey crtKey)) {
            throw new IllegalArgumentException("JWT private key does not expose RSA CRT parameters");
        }
        return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(
                new RSAPublicKeySpec(crtKey.getModulus(), crtKey.getPublicExponent()));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
