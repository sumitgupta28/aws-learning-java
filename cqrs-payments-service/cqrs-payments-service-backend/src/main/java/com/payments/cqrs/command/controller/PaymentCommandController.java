package com.payments.cqrs.command.controller;

import com.payments.cqrs.command.dto.AuthorizePaymentRequest;
import com.payments.cqrs.command.dto.PaymentCommandResponse;
import com.payments.cqrs.command.dto.RefundPaymentRequest;
import com.payments.cqrs.command.dto.VersionedPaymentCommand;
import com.payments.cqrs.command.service.PaymentCommandService;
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
 * Exposes state-changing payment commands.
 */
@RestController
@RequestMapping("/api/v1/commands/payments")
public class PaymentCommandController {

    private final PaymentCommandService commandService;

    /**
     * Creates the payment command controller.
     *
     * @param commandService payment command service
     */
    public PaymentCommandController(PaymentCommandService commandService) {
        this.commandService = commandService;
    }

    /**
     * Authorizes a new payment or replays a matching idempotent authorization.
     *
     * @param request authorization request
     * @return accepted payment state with query location
     */
    @PostMapping("/authorize")
    @Operation(summary = "Authorize a payment idempotently")
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Payment authorization accepted"),
            @ApiResponse(responseCode = "400", description = "Invalid request"),
            @ApiResponse(responseCode = "409", description = "Idempotency key payload conflict")
    })
    public ResponseEntity<PaymentCommandResponse> authorize(
            @Valid @RequestBody AuthorizePaymentRequest request) {
        return accepted(commandService.authorize(request));
    }

    /**
     * Captures an authorized payment.
     *
     * @param paymentId payment identifier
     * @param request versioned capture request
     * @return accepted payment state with query location
     */
    @PostMapping("/{paymentId}/capture")
    @Operation(summary = "Capture an authorized payment")
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Capture accepted"),
            @ApiResponse(responseCode = "404", description = "Payment not found"),
            @ApiResponse(responseCode = "409", description = "Stale expected version"),
            @ApiResponse(responseCode = "422", description = "Invalid payment transition")
    })
    public ResponseEntity<PaymentCommandResponse> capture(
            @PathVariable UUID paymentId,
            @Valid @RequestBody VersionedPaymentCommand request) {
        return accepted(commandService.capture(paymentId, request));
    }

    /**
     * Refunds part or all captured funds.
     *
     * @param paymentId payment identifier
     * @param request refund request
     * @return accepted payment state with query location
     */
    @PostMapping("/{paymentId}/refund")
    @Operation(summary = "Refund captured payment funds")
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Refund accepted"),
            @ApiResponse(responseCode = "404", description = "Payment not found"),
            @ApiResponse(responseCode = "409", description = "Stale expected version"),
            @ApiResponse(responseCode = "422", description = "Invalid refund amount or transition")
    })
    public ResponseEntity<PaymentCommandResponse> refund(
            @PathVariable UUID paymentId,
            @Valid @RequestBody RefundPaymentRequest request) {
        return accepted(commandService.refund(paymentId, request));
    }

    /**
     * Cancels an authorized, uncaptured payment.
     *
     * @param paymentId payment identifier
     * @param request versioned cancellation request
     * @return accepted payment state with query location
     */
    @PostMapping("/{paymentId}/cancel")
    @Operation(summary = "Cancel an authorized payment")
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Cancellation accepted"),
            @ApiResponse(responseCode = "404", description = "Payment not found"),
            @ApiResponse(responseCode = "409", description = "Stale expected version"),
            @ApiResponse(responseCode = "422", description = "Invalid cancellation transition")
    })
    public ResponseEntity<PaymentCommandResponse> cancel(
            @PathVariable UUID paymentId,
            @Valid @RequestBody VersionedPaymentCommand request) {
        return accepted(commandService.cancel(paymentId, request));
    }

    private ResponseEntity<PaymentCommandResponse> accepted(PaymentCommandResponse response) {
        return ResponseEntity.accepted()
                .location(URI.create("/api/v1/queries/payments/" + response.paymentId()))
                .body(response);
    }
}
