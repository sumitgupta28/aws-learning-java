package com.example.eventsourcedpayment.service;

import com.example.eventsourcedpayment.dto.AuthorizePaymentRequest;
import com.example.eventsourcedpayment.dto.CancelPaymentRequest;
import com.example.eventsourcedpayment.dto.CapturePaymentRequest;
import com.example.eventsourcedpayment.dto.InitiatePaymentRequest;
import com.example.eventsourcedpayment.dto.PaymentInitiationResult;
import com.example.eventsourcedpayment.dto.PaymentResponse;
import com.example.eventsourcedpayment.dto.RefundPaymentRequest;
import com.example.eventsourcedpayment.exceptions.IdempotencyConflictException;
import com.example.eventsourcedpayment.exceptions.OptimisticConcurrencyException;
import com.example.eventsourcedpayment.exceptions.PaymentNotFoundException;
import com.example.eventsourcedpayment.model.PaymentAuthorizationFailed;
import com.example.eventsourcedpayment.model.PaymentAuthorized;
import com.example.eventsourcedpayment.model.PaymentCancelled;
import com.example.eventsourcedpayment.model.PaymentCaptured;
import com.example.eventsourcedpayment.model.PaymentEvent;
import com.example.eventsourcedpayment.model.PaymentInitiated;
import com.example.eventsourcedpayment.model.PaymentIntent;
import com.example.eventsourcedpayment.model.PaymentRefunded;
import com.example.eventsourcedpayment.repository.PaymentIdempotencyRepository;
import com.example.eventsourcedpayment.repository.PostgresEventStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Handles payment commands and rehydrates aggregate state from the event store.
 */
@Service
@Transactional(readOnly = true)
public class PaymentCommandService {

    private final PostgresEventStore eventStore;
    private final PaymentIdempotencyRepository idempotencyRepository;
    private final PaymentEventPersistenceService persistenceService;
    private final Clock clock;

    /**
     * Creates the payment command service.
     *
     * @param eventStore payment event repository
     * @param idempotencyRepository initiation idempotency repository
     * @param persistenceService atomic event/outbox persistence boundary
     * @param clock event clock
     */
    public PaymentCommandService(
            PostgresEventStore eventStore,
            PaymentIdempotencyRepository idempotencyRepository,
            PaymentEventPersistenceService persistenceService,
            Clock clock) {
        this.eventStore = eventStore;
        this.idempotencyRepository = idempotencyRepository;
        this.persistenceService = persistenceService;
        this.clock = clock;
    }

    /**
     * Initiates a new payment or returns an existing idempotent result.
     *
     * @param request initiation command
     * @return payment and creation indicator
     */
    @Transactional
    public PaymentInitiationResult initiate(InitiatePaymentRequest request) {
        final UUID candidatePaymentId = UUID.randomUUID();
        final Instant now = clock.instant();
        if (!idempotencyRepository.claim(request.idempotencyKey(), candidatePaymentId, now)) {
            final UUID existingPaymentId = idempotencyRepository.findPaymentId(request.idempotencyKey())
                    .orElseThrow(() -> new IllegalStateException("Idempotency claim disappeared"));
            return new PaymentInitiationResult(
                    existingInitiation(existingPaymentId, request),
                    false);
        }

        final PaymentInitiated event = new PaymentInitiated(
                UUID.randomUUID(),
                candidatePaymentId,
                request.orderId(),
                request.amount(),
                request.currency(),
                request.idempotencyKey(),
                now);
        final PaymentIntent payment = PaymentIntent.initiate(event);
        persistenceService.append(event, 1);
        return new PaymentInitiationResult(PaymentResponse.from(payment), true);
    }

    /**
     * Authorizes a payment or records a simulated authorization decline.
     *
     * @param paymentId aggregate identifier
     * @param request authorization command
     * @return resulting payment
     */
    @Transactional
    public PaymentResponse authorize(UUID paymentId, AuthorizePaymentRequest request) {
        final List<PaymentEvent> events = loadEvents(paymentId);
        final PaymentIntent payment = rehydrateExpected(paymentId, events, request.expectedVersion());
        final PaymentEvent event;
        if (request.simulateDecline()) {
            event = payment.failAuthorization(new PaymentAuthorizationFailed(
                    UUID.randomUUID(),
                    paymentId,
                    request.declineCode(),
                    request.reason(),
                    clock.instant()), request.currency());
        } else {
            event = payment.authorize(new PaymentAuthorized(
                    UUID.randomUUID(),
                    paymentId,
                    request.authorizationRef(),
                    request.authorizedAmount(),
                    request.expiresAt(),
                    clock.instant()), request.currency());
        }
        return appendAndRespond(events, event, request.expectedVersion());
    }

    /**
     * Captures authorized funds.
     *
     * @param paymentId aggregate identifier
     * @param request capture command
     * @return resulting payment
     */
    @Transactional
    public PaymentResponse capture(UUID paymentId, CapturePaymentRequest request) {
        final List<PaymentEvent> events = loadEvents(paymentId);
        final PaymentIntent payment = rehydrateExpected(paymentId, events, request.expectedVersion());
        final PaymentCaptured event = payment.capture(new PaymentCaptured(
                UUID.randomUUID(),
                paymentId,
                request.captureRef(),
                request.capturedAmount(),
                clock.instant()), request.currency());
        return appendAndRespond(events, event, request.expectedVersion());
    }

    /**
     * Refunds captured funds.
     *
     * @param paymentId aggregate identifier
     * @param request refund command
     * @return resulting payment
     */
    @Transactional
    public PaymentResponse refund(UUID paymentId, RefundPaymentRequest request) {
        final List<PaymentEvent> events = loadEvents(paymentId);
        final PaymentIntent payment = rehydrateExpected(paymentId, events, request.expectedVersion());
        final PaymentRefunded event = payment.refund(new PaymentRefunded(
                UUID.randomUUID(),
                paymentId,
                request.refundRef(),
                request.refundedAmount(),
                request.reason(),
                clock.instant()), request.currency());
        return appendAndRespond(events, event, request.expectedVersion());
    }

    /**
     * Cancels an initiated or uncaptured authorized payment.
     *
     * @param paymentId aggregate identifier
     * @param request cancellation command
     * @return resulting payment
     */
    @Transactional
    public PaymentResponse cancel(UUID paymentId, CancelPaymentRequest request) {
        final List<PaymentEvent> events = loadEvents(paymentId);
        final PaymentIntent payment = rehydrateExpected(paymentId, events, request.expectedVersion());
        final PaymentCancelled event = payment.cancel(new PaymentCancelled(
                UUID.randomUUID(),
                paymentId,
                request.reason(),
                clock.instant()));
        return appendAndRespond(events, event, request.expectedVersion());
    }

    private PaymentResponse existingInitiation(UUID paymentId, InitiatePaymentRequest request) {
        final List<PaymentEvent> events = loadEvents(paymentId);
        final PaymentInitiated initiated = (PaymentInitiated) events.getFirst();
        if (!initiated.orderId().equals(request.orderId())
                || initiated.amount().compareTo(request.amount()) != 0
                || !initiated.currency().equals(request.currency())) {
            throw new IdempotencyConflictException(request.idempotencyKey());
        }
        return PaymentResponse.from(PaymentIntent.rehydrate(events));
    }

    private List<PaymentEvent> loadEvents(UUID paymentId) {
        final List<PaymentEvent> events = eventStore.findByPaymentId(paymentId);
        if (events.isEmpty()) {
            throw new PaymentNotFoundException(paymentId);
        }
        return events;
    }

    private PaymentIntent rehydrateExpected(
            UUID paymentId,
            List<PaymentEvent> events,
            long expectedVersion) {
        final PaymentIntent payment = PaymentIntent.rehydrate(events);
        if (payment.version() != expectedVersion) {
            throw new OptimisticConcurrencyException(paymentId, expectedVersion);
        }
        return payment;
    }

    private PaymentResponse appendAndRespond(
            List<PaymentEvent> events,
            PaymentEvent newEvent,
            long expectedVersion) {
        persistenceService.append(newEvent, expectedVersion + 1);
        final List<PaymentEvent> updatedEvents = new ArrayList<>(events);
        updatedEvents.add(newEvent);
        return PaymentResponse.from(PaymentIntent.rehydrate(updatedEvents));
    }
}
