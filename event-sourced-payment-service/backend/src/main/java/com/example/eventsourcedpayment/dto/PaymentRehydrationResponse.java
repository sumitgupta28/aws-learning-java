package com.example.eventsourcedpayment.dto;

import java.util.List;

/**
 * Represents payment state reconstructed through a requested event version.
 *
 * @param requestedVersion requested aggregate version
 * @param currentVersion latest persisted aggregate version
 * @param payment reconstructed payment
 * @param appliedEventTypes event types included in the fold
 */
public record PaymentRehydrationResponse(
        long requestedVersion,
        long currentVersion,
        PaymentResponse payment,
        List<String> appliedEventTypes
) {
}
