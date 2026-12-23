package com.payments.cqrs.query.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.payments.cqrs.query.exceptions.InvalidCursorException;
import com.payments.cqrs.query.model.PaymentCursor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * Encodes merchant-bound, HMAC-authenticated keyset pagination cursors.
 */
@Component
public class PaymentCursorCodec {

    private static final int CURSOR_VERSION = 1;
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final ObjectMapper objectMapper;
    private final byte[] secret;

    /**
     * Creates the cursor codec.
     *
     * @param objectMapper JSON mapper
     * @param secret shared cursor signing secret
     */
    public PaymentCursorCodec(
            ObjectMapper objectMapper,
            @Value("${app.query.cursor-secret}") String secret) {
        this.objectMapper = objectMapper;
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Encodes an opaque cursor value.
     *
     * @param cursor decoded cursor
     * @return URL-safe signed cursor
     */
    public String encode(PaymentCursor cursor) {
        final CursorPayload payload = new CursorPayload(
                CURSOR_VERSION,
                cursor.merchantId(),
                cursor.createdAt(),
                cursor.paymentId());
        try {
            final byte[] payloadBytes = objectMapper.writeValueAsBytes(payload);
            return encode(payloadBytes) + "." + encode(signature(payloadBytes));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not encode payment cursor", exception);
        }
    }

    /**
     * Decodes and authenticates a cursor for one merchant.
     *
     * @param value encoded cursor
     * @param merchantId expected merchant identifier
     * @return decoded keyset position
     */
    public PaymentCursor decode(String value, String merchantId) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            final String[] segments = value.split("\\.", -1);
            if (segments.length != 2) {
                throw new InvalidCursorException("Cursor format is invalid");
            }
            final byte[] payloadBytes = decode(segments[0]);
            final byte[] suppliedSignature = decode(segments[1]);
            if (!MessageDigest.isEqual(signature(payloadBytes), suppliedSignature)) {
                throw new InvalidCursorException("Cursor signature is invalid");
            }
            final CursorPayload payload = objectMapper.readValue(payloadBytes, CursorPayload.class);
            if (payload.version() != CURSOR_VERSION
                    || !merchantId.equals(payload.merchantId())) {
                throw new InvalidCursorException("Cursor is not valid for this merchant");
            }
            return new PaymentCursor(
                    payload.merchantId(),
                    payload.createdAt(),
                    payload.paymentId());
        } catch (InvalidCursorException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new InvalidCursorException("Cursor is invalid", exception);
        }
    }

    private byte[] signature(byte[] payload) {
        try {
            final Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
            return mac.doFinal(payload);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not sign payment cursor", exception);
        }
    }

    private String encode(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    private byte[] decode(String value) {
        return Base64.getUrlDecoder().decode(value);
    }

    private record CursorPayload(
            int version,
            String merchantId,
            Instant createdAt,
            UUID paymentId) {
    }
}
