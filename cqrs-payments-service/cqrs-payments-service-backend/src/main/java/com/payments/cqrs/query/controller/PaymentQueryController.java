package com.payments.cqrs.query.controller;

import com.payments.cqrs.query.dto.PaymentPageResponse;
import com.payments.cqrs.query.dto.PaymentSummaryResponse;
import com.payments.cqrs.query.service.PaymentQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Exposes read-only projected payment queries.
 */
@RestController
@RequestMapping("/api/v1/queries/payments")
@Validated
public class PaymentQueryController {

    private final PaymentQueryService queryService;

    /**
     * Creates the payment query controller.
     *
     * @param queryService read-model query service
     */
    public PaymentQueryController(PaymentQueryService queryService) {
        this.queryService = queryService;
    }

    /**
     * Gets one projected payment.
     *
     * @param paymentId payment identifier
     * @return projected payment
     */
    @GetMapping("/{paymentId}")
    @Operation(summary = "Get a projected payment")
    @ApiResponse(responseCode = "200", description = "Projected payment")
    @ApiResponse(responseCode = "404", description = "Projected payment not yet available")
    public PaymentSummaryResponse findById(@PathVariable UUID paymentId) {
        return queryService.findById(paymentId);
    }

    /**
     * Lists merchant payments with keyset pagination.
     *
     * @param merchantId merchant identifier
     * @param limit page size
     * @param cursor optional previous page cursor
     * @return projected payment page
     */
    @GetMapping
    @Operation(summary = "List projected merchant payments")
    @ApiResponse(responseCode = "200", description = "Projected payment page")
    @ApiResponse(responseCode = "400", description = "Invalid pagination request")
    public PaymentPageResponse findByMerchant(
            @RequestParam @NotBlank String merchantId,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit,
            @RequestParam(required = false) String cursor) {
        return queryService.findByMerchant(merchantId, limit, cursor);
    }
}
