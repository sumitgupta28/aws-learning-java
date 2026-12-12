package com.example.paginationlab.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Strongly typed GraphQL filters applied to transaction queries. */
public record TransactionFilterInput(
        String keyword,
        List<String> categories,
        List<String> statuses,
        BigDecimal minAmount,
        BigDecimal maxAmount,
        Instant createdAfter,
        Instant createdBefore
) {
}
