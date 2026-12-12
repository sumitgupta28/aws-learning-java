package com.example.paginationlab.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/** Optional values used when simulating a live insert. */
public record SimulateInsertRequest(
        @Email String customerEmail,
        @NotBlank String category,
        @NotBlank String status,
        @NotNull @Positive BigDecimal amount
) {
}
