package com.example.eventsourcedpayment.dto;

/**
 * Distinguishes new payment creation from idempotent reuse.
 *
 * @param payment payment response
 * @param created whether this request created a new aggregate
 */
public record PaymentInitiationResult(PaymentResponse payment, boolean created) {
}
