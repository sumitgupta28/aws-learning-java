package com.payments.cqrs.query.dto;

import java.util.List;

/**
 * One keyset-paginated page of projected payments.
 *
 * @param items page items
 * @param nextCursor opaque cursor for the next page
 * @param hasNextPage whether another page is available
 */
public record PaymentPageResponse(
        List<PaymentSummaryResponse> items,
        String nextCursor,
        boolean hasNextPage) {

    /**
     * Creates an immutable response copy.
     *
     * @param items page items
     * @param nextCursor next-page cursor
     * @param hasNextPage whether another page exists
     */
    public PaymentPageResponse {
        items = List.copyOf(items);
    }
}
