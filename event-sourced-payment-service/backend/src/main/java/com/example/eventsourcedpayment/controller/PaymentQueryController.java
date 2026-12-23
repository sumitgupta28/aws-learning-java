package com.example.eventsourcedpayment.controller;

import com.example.eventsourcedpayment.dto.PaymentEventResponse;
import com.example.eventsourcedpayment.dto.PaymentRehydrationResponse;
import com.example.eventsourcedpayment.dto.PaymentSummaryResponse;
import com.example.eventsourcedpayment.dto.PaymentTimelineResponse;
import com.example.eventsourcedpayment.service.PaymentQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Exposes projected payment queries and immutable event inspection.
 */
@RestController
@RequestMapping("/api/payments")
public class PaymentQueryController {

    private final PaymentQueryService queryService;

    /**
     * Creates the query controller.
     *
     * @param queryService payment query service
     */
    public PaymentQueryController(PaymentQueryService queryService) {
        this.queryService = queryService;
    }

    /**
     * Lists projected payments.
     *
     * @return payment summaries
     */
    @GetMapping
    @Operation(summary = "List projected payments")
    @ApiResponse(responseCode = "200", description = "Payment summaries")
    public List<PaymentSummaryResponse> findAll() {
        return queryService.findAll();
    }

    /**
     * Gets a projected payment.
     *
     * @param paymentId payment identifier
     * @return payment summary
     */
    @GetMapping("/{paymentId}")
    @Operation(summary = "Get a projected payment")
    @ApiResponse(responseCode = "200", description = "Payment summary")
    public PaymentSummaryResponse findById(@PathVariable UUID paymentId) {
        return queryService.findById(paymentId);
    }

    /**
     * Gets immutable payment events.
     *
     * @param paymentId payment identifier
     * @return event envelopes
     */
    @GetMapping("/{paymentId}/events")
    @Operation(summary = "Inspect immutable payment events")
    @ApiResponse(responseCode = "200", description = "Ordered event history")
    public List<PaymentEventResponse> events(@PathVariable UUID paymentId) {
        return queryService.findEvents(paymentId);
    }

    /**
     * Gets the projected payment timeline.
     *
     * @param paymentId payment identifier
     * @return timeline entries
     */
    @GetMapping("/{paymentId}/timeline")
    @Operation(summary = "Get payment audit timeline")
    @ApiResponse(responseCode = "200", description = "Projected timeline")
    public List<PaymentTimelineResponse> timeline(@PathVariable UUID paymentId) {
        return queryService.findTimeline(paymentId);
    }

    /**
     * Reconstructs aggregate state through an optional version.
     *
     * @param paymentId payment identifier
     * @param toVersion requested inclusive version
     * @return reconstructed payment state
     */
    @GetMapping("/{paymentId}/rehydrate")
    @Operation(summary = "Rehydrate a payment to a historical version")
    @ApiResponse(responseCode = "200", description = "Reconstructed aggregate state")
    public PaymentRehydrationResponse rehydrate(
            @PathVariable UUID paymentId,
            @RequestParam(required = false) Long toVersion) {
        return queryService.rehydrate(paymentId, toVersion);
    }
}
