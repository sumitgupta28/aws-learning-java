package com.example.eventsourcedpayment.repository;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Daily settlement ledger persistence row.
 *
 * @param settlementDate UTC settlement date
 * @param currency payment currency
 * @param grossCaptured cumulative captured value
 * @param totalRefunded cumulative refunded value
 * @param netSettled captured minus refunded
 */
public record DailyLedgerRow(
        LocalDate settlementDate,
        String currency,
        BigDecimal grossCaptured,
        BigDecimal totalRefunded,
        BigDecimal netSettled
) {
}
