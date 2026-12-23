package com.example.eventsourcedpayment.dto;

/**
 * Reports how many records an administrative operation processed.
 *
 * @param operation operation name
 * @param processedCount records or event positions processed
 */
public record OperationCountResponse(String operation, int processedCount) {
}
