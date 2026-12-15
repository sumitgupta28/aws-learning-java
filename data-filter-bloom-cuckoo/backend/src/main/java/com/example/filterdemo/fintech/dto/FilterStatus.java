package com.example.filterdemo.fintech.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Runtime contents and approximate cardinality of the fintech filter. */
@Schema(description = "Current Bloom-filter status")
public record FilterStatus(
        @Schema(description = "Identifiers inserted at startup") List<String> seededItems,
        @Schema(description = "Identifiers added through the API") List<String> addedItems,
        @Schema(description = "Approximate number of elements in the Bloom filter") long approximateElementCount) {
}
