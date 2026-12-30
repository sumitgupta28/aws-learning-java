package com.company.orderplatform.payment.dto;

import java.math.BigDecimal;

/**
 * Payment processor input.
 *
 * @param orderId order identifier
 * @param token deterministic gateway token
 * @param amount amount to charge
 * @param currency ISO currency
 */
public record PaymentRequest(String orderId, String token, BigDecimal amount, String currency) {
}
