package com.example.quickbite.debug.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * Metadata of one MongoDB index.
 *
 * @param collection the collection
 * @param name       the index name
 * @param keys       key fields with direction ({@code 1}, {@code -1} or {@code 2dsphere})
 * @param kinds      classification: primary, unique, 2dsphere, multikey, compound, compound ESR, TTL
 * @param unique     whether the index is unique
 * @param ttlSeconds expireAfterSeconds, or null when not a TTL index
 */
@Schema(description = "Active MongoDB index")
public record IndexResponse(String collection, String name, List<Key> keys, List<String> kinds, boolean unique,
                            Long ttlSeconds) {

    /**
     * One indexed field.
     *
     * @param field     field path
     * @param direction {@code 1}, {@code -1} or {@code 2dsphere}
     */
    public record Key(String field, String direction) {
    }
}
