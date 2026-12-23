package com.example.eventsourcedpayment.dto;

import com.example.eventsourcedpayment.repository.DailyLedgerRow;

import java.math.BigDecimal;
import java.time.LocalDate;
import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * Projected daily settlement totals.
 *
 * @param settlementDate UTC settlement date
 * @param currency settlement currency
 * @param grossCaptured captured value
 * @param totalRefunded refunded value
 * @param netSettled net settlement
 */
public record DailyLedgerResponse(
        LocalDate settlementDate,
        String currency,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal grossCaptured,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalRefunded,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal netSettled
) {

    /**
     * Maps a ledger row.
     *
     * @param row repository row
     * @return response DTO
     */
    public static DailyLedgerResponse from(DailyLedgerRow row) {
        return new DailyLedgerResponse(
                row.settlementDate(),
                row.currency(),
                row.grossCaptured(),
                row.totalRefunded(),
                row.netSettled());
    }
}
