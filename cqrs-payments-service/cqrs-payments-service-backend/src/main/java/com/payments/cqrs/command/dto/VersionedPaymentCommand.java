package com.payments.cqrs.command.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Positive;

/**
 * Common payload for capture and cancellation commands.
 *
 * @param expectedVersion expected aggregate version
 */
public record VersionedPaymentCommand(
        @Schema(example = "1")
        @Positive long expectedVersion) {
}
