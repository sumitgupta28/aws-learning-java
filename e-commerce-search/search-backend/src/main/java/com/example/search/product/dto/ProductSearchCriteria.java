package com.example.search.product.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Normalised search filters. Null or empty values mean "filter not applied".
 *
 * @param query          full-text query
 * @param categoryId     exact category
 * @param minPrice       minimum price
 * @param maxPrice       maximum price
 * @param tags           tags that must all be present
 * @param attributesJson JSON object the attributes must contain
 * @param sort           sort order
 */
public record ProductSearchCriteria(
        String query,
        Integer categoryId,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        List<String> tags,
        String attributesJson,
        SortOrder sort) {
}
