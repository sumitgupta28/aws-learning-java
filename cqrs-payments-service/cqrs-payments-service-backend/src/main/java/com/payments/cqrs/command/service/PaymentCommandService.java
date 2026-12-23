package com.payments.cqrs.command.service;

import com.payments.cqrs.command.dto.AuthorizePaymentRequest;
import com.payments.cqrs.command.dto.PaymentCommandResponse;
import com.payments.cqrs.command.dto.RefundPaymentRequest;
import com.payments.cqrs.command.dto.VersionedPaymentCommand;
import com.payments.cqrs.command.exceptions.IdempotencyConflictException;
import com.payments.cqrs.command.exceptions.OptimisticConcurrencyException;
import com.payments.cqrs.command.exceptions.PaymentNotFoundException;
import com.payments.cqrs.command.model.Payment;
import com.payments.cqrs.command.model.PaymentEvent;
import com.payments.cqrs.command.repository.OutboxRepository;
import com.payments.cqrs.command.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Owns payment command validation, optimistic persistence, and outbox atomicity.
 */
@Service
@Transactional(readOnly = true)
public class PaymentCommandService {

    private static final Logger LOG = LoggerFactory.getLogger(PaymentCommandService.class);

    private final PaymentRepository paymentRepository;
    private final OutboxRepository outboxRepository;
    private final Clock clock;

    /**
     * Creates the payment command service.
     *
     * @param paymentRepository command-side payment repository
     * @param outboxRepository transactional outbox repository
     * @param clock command clock
     */
    public PaymentCommandService(
            PaymentRepository paymentRepository,
            OutboxRepository outboxRepository,
            Clock clock) {
        this.paymentRepository = paymentRepository;
        this.outboxRepository = outboxRepository;
        this.clock = clock;
    }

    /**
     * Authorizes a new payment or returns a matching idempotent result.
     *
     * @param request authorization command
     * @return accepted payment state
     */
    @Transactional
    public PaymentCommandResponse authorize(AuthorizePaymentRequest request) {
        final Optional<Payment> existing = paymentRepository.findByIdempotencyKey(request.idempotencyKey());
        if (existing.isPresent()) {
            return existingAuthorization(existing.orElseThrow(), request);
        }

        final Instant now = clock.instant();
        final Payment payment = Payment.authorize(
                request.merchantId(),
                request.orderId(),
                request.idempotencyKey(),
                request.amountCents(),
                request.currency(),
                now);
        if (paymentRepository.insertIfAbsent(payment)) {
            final PaymentEvent event = PaymentEvent.authorized(payment, now);
            outboxRepository.enqueue(event);
            logAccepted(event);
            return PaymentCommandResponse.from(payment);
        }

        final Payment concurrentWinner = paymentRepository.findByIdempotencyKey(request.idempotencyKey())
                .orElseThrow(() -> new IllegalStateException(
                        "Concurrent idempotency claim disappeared: " + request.idempotencyKey()));
        return existingAuthorization(concurrentWinner, request);
    }

    /**
     * Captures the full authorized payment amount.
     *
     * @param paymentId payment identifier
     * @param request versioned command
     * @return accepted payment state
     */
    @Transactional
    public PaymentCommandResponse capture(UUID paymentId, VersionedPaymentCommand request) {
        final Instant now = clock.instant();
        final Payment current = requireExpectedVersion(paymentId, request.expectedVersion());
        final Payment updated = current.capture(now);
        return persistTransition(current, updated, PaymentEvent.captured(updated, now));
    }

    /**
     * Refunds part or all captured funds.
     *
     * @param paymentId payment identifier
     * @param request refund command
     * @return accepted payment state
     */
    @Transactional
    public PaymentCommandResponse refund(UUID paymentId, RefundPaymentRequest request) {
        final Instant now = clock.instant();
        final Payment current = requireExpectedVersion(paymentId, request.expectedVersion());
        final Payment updated = current.refund(request.refundedCents(), now);
        final PaymentEvent event = updated.refundedCents() == updated.capturedCents()
                ? PaymentEvent.refunded(updated, now)
                : PaymentEvent.partiallyRefunded(updated, now);
        return persistTransition(current, updated, event);
    }

    /**
     * Cancels an authorized, uncaptured payment.
     *
     * @param paymentId payment identifier
     * @param request versioned command
     * @return accepted payment state
     */
    @Transactional
    public PaymentCommandResponse cancel(UUID paymentId, VersionedPaymentCommand request) {
        final Instant now = clock.instant();
        final Payment current = requireExpectedVersion(paymentId, request.expectedVersion());
        final Payment updated = current.cancel(now);
        return persistTransition(current, updated, PaymentEvent.cancelled(updated, now));
    }

    private PaymentCommandResponse existingAuthorization(
            Payment existing,
            AuthorizePaymentRequest request) {
        if (!existing.matchesAuthorization(
                request.merchantId(),
                request.orderId(),
                request.amountCents(),
                request.currency())) {
            throw new IdempotencyConflictException(request.idempotencyKey());
        }
        LOG.atInfo()
                .addKeyValue("paymentId", existing.id())
                .addKeyValue("merchantId", existing.merchantId())
                .addKeyValue("aggregateVersion", existing.version())
                .log("Replayed idempotent payment authorization");
        return PaymentCommandResponse.from(existing);
    }

    private Payment requireExpectedVersion(UUID paymentId, long expectedVersion) {
        final Payment current = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
        if (current.version() != expectedVersion) {
            throw new OptimisticConcurrencyException(paymentId, expectedVersion);
        }
        return current;
    }

    private PaymentCommandResponse persistTransition(
            Payment current,
            Payment updated,
            PaymentEvent event) {
        final int updatedRows = paymentRepository.updateAtVersion(updated, current.version());
        if (updatedRows != 1) {
            throw new OptimisticConcurrencyException(current.id(), current.version());
        }
        outboxRepository.enqueue(event);
        logAccepted(event);
        return PaymentCommandResponse.from(updated);
    }

    private void logAccepted(PaymentEvent event) {
        LOG.atInfo()
                .addKeyValue("paymentId", event.payment().id())
                .addKeyValue("merchantId", event.payment().merchantId())
                .addKeyValue("aggregateVersion", event.payment().version())
                .addKeyValue("eventType", event.eventType())
                .log("Payment command accepted");
    }
}
