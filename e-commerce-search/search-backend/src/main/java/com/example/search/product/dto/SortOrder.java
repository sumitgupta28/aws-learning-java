package com.example.search.product.dto;

/** Supported sort orders. */
public enum SortOrder {
    RELEVANCE, PRICE_ASC, PRICE_DESC;

    /**
     * Parses the {@code sort} request parameter.
     *
     * @param value raw value such as {@code price_asc}; may be null
     * @return the matching order, defaulting to {@link #RELEVANCE}
     * @throws IllegalArgumentException when the value is unknown
     */
    public static SortOrder fromParam(final String value) {
        if (value == null || value.isBlank()) {
            return RELEVANCE;
        }
        return switch (value.trim().toLowerCase()) {
            case "relevance" -> RELEVANCE;
            case "price_asc" -> PRICE_ASC;
            case "price_desc" -> PRICE_DESC;
            default -> throw new IllegalArgumentException(
                    "Unsupported sort '" + value + "'. Use relevance, price_asc or price_desc");
        };
    }
}
