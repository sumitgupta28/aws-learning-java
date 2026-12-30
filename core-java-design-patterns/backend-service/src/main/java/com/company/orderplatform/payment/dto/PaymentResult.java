package com.company.orderplatform.payment.dto;

import java.math.BigDecimal;

/**
 * Successful payment result.
 *
 * @param paymentId payment identifier
 * @param orderId order identifier
 * @param amount charged amount
 * @param currency ISO currency
 */
public record PaymentResult(String paymentId, String orderId, BigDecimal amount, String currency) {
}
