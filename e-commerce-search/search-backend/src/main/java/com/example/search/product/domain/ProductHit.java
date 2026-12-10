package com.example.search.product.domain;

/**
 * A matching product with its optional full-text rank.
 *
 * @param product   the product
 * @param relevance {@code ts_rank} value, null when no text query was supplied
 */
public record ProductHit(Product product, Double relevance) {
}
