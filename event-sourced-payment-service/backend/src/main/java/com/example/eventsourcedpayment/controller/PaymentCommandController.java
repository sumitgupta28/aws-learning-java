package com.example.eventsourcedpayment.controller;

import com.example.eventsourcedpayment.dto.AuthorizePaymentRequest;
import com.example.eventsourcedpayment.dto.CancelPaymentRequest;
import com.example.eventsourcedpayment.dto.CapturePaymentRequest;
import com.example.eventsourcedpayment.dto.InitiatePaymentRequest;
import com.example.eventsourcedpayment.dto.PaymentInitiationResult;
import com.example.eventsourcedpayment.dto.PaymentResponse;
import com.example.eventsourcedpayment.dto.RefundPaymentRequest;
import com.example.eventsourcedpayment.service.PaymentCommandService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

/**
 * Exposes payment lifecycle commands.
 */
@RestController
@RequestMapping("/api/payments")
public class PaymentCommandController {

    private final PaymentCommandService commandService;

    /**
     * Creates the command controller.
     *
     * @param commandService command handler
     */
    public PaymentCommandController(PaymentCommandService commandService) {
        this.commandService = commandService;
    }

    /**
     * Initiates a payment or returns an existing idempotent payment.
     *
     * @param request initiation command
     * @return created or existing payment
     */
    @PostMapping
    @Operation(summary = "Initiate a payment")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Payment initiated"),
            @ApiResponse(responseCode = "200", description = "Existing idempotent payment returned"),
            @ApiResponse(responseCode = "409", description = "Idempotency key payload conflict")
    })
    public ResponseEntity<PaymentResponse> initiate(@Valid @RequestBody InitiatePaymentRequest request) {
        final PaymentInitiationResult result = commandService.initiate(request);
        if (!result.created()) {
            return ResponseEntity.ok(result.payment());
        }
        return ResponseEntity.created(
                        URI.create("/api/payments/" + result.payment().paymentId()))
                .body(result.payment());
    }

    /**
     * Authorizes a payment or records a simulated decline.
     *
     * @param paymentId payment identifier
     * @param request authorization command
     * @return resulting payment
     */
    @PostMapping("/{paymentId}/authorize")
    @Operation(summary = "Authorize or decline a payment")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment authorization processed"),
            @ApiResponse(responseCode = "409", description = "Stale aggregate version"),
            @ApiResponse(responseCode = "422", description = "Domain invariant violation")
    })
    public PaymentResponse authorize(
            @PathVariable UUID paymentId,
            @Valid @RequestBody AuthorizePaymentRequest request) {
        return commandService.authorize(paymentId, request);
    }

    /**
     * Captures authorized funds.
     *
     * @param paymentId payment identifier
     * @param request capture command
     * @return resulting payment
     */
    @PostMapping("/{paymentId}/capture")
    @Operation(summary = "Capture authorized payment funds")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Funds captured"),
            @ApiResponse(responseCode = "409", description = "Stale aggregate version"),
            @ApiResponse(responseCode = "422", description = "Capture invariant violation")
    })
    public PaymentResponse capture(
            @PathVariable UUID paymentId,
            @Valid @RequestBody CapturePaymentRequest request) {
        return commandService.capture(paymentId, request);
    }

    /**
     * Refunds captured funds.
     *
     * @param paymentId payment identifier
     * @param request refund command
     * @return resulting payment
     */
    @PostMapping("/{paymentId}/refund")
    @Operation(summary = "Refund captured payment funds")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Funds refunded"),
            @ApiResponse(responseCode = "409", description = "Stale aggregate version"),
            @ApiResponse(responseCode = "422", description = "Refund invariant violation")
    })
    public PaymentResponse refund(
            @PathVariable UUID paymentId,
            @Valid @RequestBody RefundPaymentRequest request) {
        return commandService.refund(paymentId, request);
    }

    /**
     * Cancels an eligible payment.
     *
     * @param paymentId payment identifier
     * @param request cancellation command
     * @return resulting payment
     */
    @PostMapping("/{paymentId}/cancel")
    @Operation(summary = "Cancel an uncaptured payment")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment cancelled"),
            @ApiResponse(responseCode = "409", description = "Stale aggregate version"),
            @ApiResponse(responseCode = "422", description = "Cancellation invariant violation")
    })
    public PaymentResponse cancel(
            @PathVariable UUID paymentId,
            @Valid @RequestBody CancelPaymentRequest request) {
        return commandService.cancel(paymentId, request);
    }
}
