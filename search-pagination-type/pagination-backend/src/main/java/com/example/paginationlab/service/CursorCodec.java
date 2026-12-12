package com.example.paginationlab.service;

import com.example.paginationlab.dto.CursorPayload;
import com.example.paginationlab.dto.GraphqlCursorPayload;
import com.example.paginationlab.exceptions.InvalidCursorException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;

/**
 * Encodes and authenticates opaque cursor payloads.
 */
@Component
@Slf4j
public class CursorCodec {

    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private final ObjectMapper objectMapper;
    private final byte[] secret;

    /**
     * Creates the cursor codec.
     *
     * @param objectMapper JSON serializer
     * @param cursorSecret HMAC signing secret
     */
    public CursorCodec(final ObjectMapper objectMapper,
                       @Value("${pagination.cursor-secret}") final String cursorSecret) {
        this.objectMapper = objectMapper;
        this.secret = cursorSecret.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Encodes a signed, URL-safe cursor.
     *
     * @param createdAt transaction timestamp
     * @param id transaction id
     * @param direction cursor direction
     * @return opaque cursor token
     */
    public String encode(final Instant createdAt, final Long id, final String direction) {
        try {
            final String payload = ENCODER.encodeToString(
                    objectMapper.writeValueAsBytes(new CursorPayload(createdAt, id, direction)));
            return payload + "." + ENCODER.encodeToString(sign(payload));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not encode pagination cursor", exception);
        }
    }

    /**
     * Encodes a sort-aware GraphQL cursor.
     *
     * @param payload cursor boundary
     * @return signed opaque cursor
     */
    public String encodeGraphql(final GraphqlCursorPayload payload) {
        try {
            final String encoded = ENCODER.encodeToString(objectMapper.writeValueAsBytes(payload));
            return encoded + "." + ENCODER.encodeToString(sign(encoded));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not encode GraphQL pagination cursor", exception);
        }
    }

    /**
     * Decodes a sort-aware GraphQL cursor.
     *
     * @param cursor opaque cursor
     * @return verified boundary
     */
    public GraphqlCursorPayload decodeGraphql(final String cursor) {
        final String encoded = verifiedPayload(cursor);
        try {
            final GraphqlCursorPayload payload = objectMapper.readValue(
                    DECODER.decode(encoded), GraphqlCursorPayload.class);
            if (payload.sortField() == null || payload.sortDirection() == null
                    || payload.sortValue() == null || payload.id() == null) {
                throw new InvalidCursorException("GraphQL cursor payload is invalid");
            }
            return payload;
        } catch (InvalidCursorException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new InvalidCursorException("GraphQL cursor could not be decoded", exception);
        }
    }

    /**
     * Verifies and decodes an opaque cursor.
     *
     * @param cursor opaque token
     * @return verified payload
     */
    public CursorPayload decode(final String cursor) {
        try {
            final String[] parts = cursor.split("\\.", -1);
            if (parts.length != 2) {
                throw new InvalidCursorException("Cursor must contain payload and signature");
            }
            final byte[] suppliedSignature = DECODER.decode(parts[1]);
            final byte[] expectedSignature = sign(parts[0]);
            if (!MessageDigest.isEqual(suppliedSignature, expectedSignature)) {
                throw new InvalidCursorException("Cursor signature is invalid");
            }
            final CursorPayload payload = objectMapper.readValue(DECODER.decode(parts[0]), CursorPayload.class);
            if (payload.createdAt() == null || payload.id() == null
                    || (!"NEXT".equals(payload.direction()) && !"PREV".equals(payload.direction()))) {
                throw new InvalidCursorException("Cursor payload is invalid");
            }
            return payload;
        } catch (InvalidCursorException exception) {
            throw exception;
        } catch (Exception exception) {
            log.debug("Rejected pagination cursor", exception);
            throw new InvalidCursorException("Cursor could not be decoded", exception);
        }
    }

    private String verifiedPayload(final String cursor) {
        try {
            final String[] parts = cursor.split("\\.", -1);
            if (parts.length != 2) {
                throw new InvalidCursorException("Cursor must contain payload and signature");
            }
            final byte[] suppliedSignature = DECODER.decode(parts[1]);
            if (!MessageDigest.isEqual(suppliedSignature, sign(parts[0]))) {
                throw new InvalidCursorException("Cursor signature is invalid");
            }
            return parts[0];
        } catch (InvalidCursorException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new InvalidCursorException("Cursor could not be decoded", exception);
        }
    }

    private byte[] sign(final String payload) {
        try {
            final Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Cursor HMAC is unavailable", exception);
        }
    }
}
