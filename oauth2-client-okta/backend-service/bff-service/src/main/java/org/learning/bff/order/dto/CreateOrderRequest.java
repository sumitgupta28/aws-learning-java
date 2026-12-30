package org.learning.bff.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Browser order request.
 *
 * @param item item description
 * @param quantity requested quantity
 */
public record CreateOrderRequest(
    @Schema(example = "Wireless keyboard") @NotBlank @Size(max = 120) String item,
    @Schema(example = "2", minimum = "1", maximum = "100") @Min(1) @Max(100) int quantity) {}
