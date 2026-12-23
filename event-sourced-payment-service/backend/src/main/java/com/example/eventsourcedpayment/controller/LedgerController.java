package com.example.eventsourcedpayment.controller;

import com.example.eventsourcedpayment.dto.DailyLedgerResponse;
import com.example.eventsourcedpayment.service.PaymentQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Exposes projected settlement ledger queries.
 */
@RestController
@RequestMapping("/api/ledger")
public class LedgerController {

    private final PaymentQueryService queryService;

    /**
     * Creates the ledger controller.
     *
     * @param queryService payment query service
     */
    public LedgerController(PaymentQueryService queryService) {
        this.queryService = queryService;
    }

    /**
     * Lists daily settlement totals.
     *
     * @return ledger rows
     */
    @GetMapping("/daily")
    @Operation(summary = "List daily settlement ledger")
    @ApiResponse(responseCode = "200", description = "Daily settlement totals")
    public List<DailyLedgerResponse> daily() {
        return queryService.findLedger();
    }
}
