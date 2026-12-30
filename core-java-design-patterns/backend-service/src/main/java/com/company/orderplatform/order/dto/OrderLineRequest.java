package com.company.orderplatform.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;

/**
 * Recursive item or bundle request.
 *
 * @param type {@code ITEM} or {@code BUNDLE}
 * @param productId product identifier for an item
 * @param quantity positive item quantity
 * @param name bundle display name
 * @param children nested bundle children
 */
@Schema(description = "An order line item or nested bundle")
public record OrderLineRequest(
        @Schema(example = "ITEM") @NotBlank String type,
        @Schema(example = "SKU-BOOK") String productId,
        @Schema(example = "2") Integer quantity,
        @Schema(example = "Desk bundle") String name,
        @Valid List<OrderLineRequest> children) {

    /**
     * Normalizes absent children.
     */
    public OrderLineRequest {
        children = children == null ? List.of() : List.copyOf(children);
    }
}
