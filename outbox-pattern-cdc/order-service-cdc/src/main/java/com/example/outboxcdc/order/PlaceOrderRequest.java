package com.example.outboxcdc.order;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PlaceOrderRequest(@NotBlank String bookIsbn, @NotNull @DecimalMin("0.01") BigDecimal price) {
}
