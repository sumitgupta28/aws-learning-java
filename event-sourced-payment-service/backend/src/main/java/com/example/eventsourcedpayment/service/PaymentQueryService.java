package com.example.eventsourcedpayment.service;

import com.example.eventsourcedpayment.dto.DailyLedgerResponse;
import com.example.eventsourcedpayment.dto.PaymentEventResponse;
import com.example.eventsourcedpayment.dto.PaymentRehydrationResponse;
import com.example.eventsourcedpayment.dto.PaymentResponse;
import com.example.eventsourcedpayment.dto.PaymentSummaryResponse;
import com.example.eventsourcedpayment.dto.PaymentTimelineResponse;
import com.example.eventsourcedpayment.exceptions.DomainInvariantException;
import com.example.eventsourcedpayment.exceptions.PaymentNotFoundException;
import com.example.eventsourcedpayment.model.PaymentEvent;
import com.example.eventsourcedpayment.model.PaymentIntent;
import com.example.eventsourcedpayment.repository.PaymentProjectionRepository;
import com.example.eventsourcedpayment.repository.PostgresEventStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Reads projected payment data and immutable event history.
 */
@Service
@Transactional(readOnly = true)
public class PaymentQueryService {

    private final PaymentProjectionRepository projectionRepository;
    private final PostgresEventStore eventStore;

    /**
     * Creates the query service.
     *
     * @param projectionRepository CQRS read-model repository
     * @param eventStore immutable event store
     */
    public PaymentQueryService(
            PaymentProjectionRepository projectionRepository,
            PostgresEventStore eventStore) {
        this.projectionRepository = projectionRepository;
        this.eventStore = eventStore;
    }

    /**
     * Lists projected payments.
     *
     * @return payment summaries
     */
    public List<PaymentSummaryResponse> findAll() {
        return projectionRepository.findAll().stream()
                .map(PaymentSummaryResponse::from)
                .toList();
    }

    /**
     * Finds a projected payment.
     *
     * @param paymentId payment identifier
     * @return projected summary
     */
    public PaymentSummaryResponse findById(UUID paymentId) {
        return projectionRepository.findByPaymentId(paymentId)
                .map(PaymentSummaryResponse::from)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }

    /**
     * Lists immutable event envelopes for a payment.
     *
     * @param paymentId payment identifier
     * @return event history
     */
    public List<PaymentEventResponse> findEvents(UUID paymentId) {
        final List<PaymentEventResponse> events = eventStore.findStoredByPaymentId(paymentId).stream()
                .map(PaymentEventResponse::from)
                .toList();
        if (events.isEmpty()) {
            throw new PaymentNotFoundException(paymentId);
        }
        return events;
    }

    /**
     * Lists the projected audit timeline.
     *
     * @param paymentId payment identifier
     * @return timeline entries
     */
    public List<PaymentTimelineResponse> findTimeline(UUID paymentId) {
        if (eventStore.findByPaymentId(paymentId).isEmpty()) {
            throw new PaymentNotFoundException(paymentId);
        }
        return projectionRepository.findTimeline(paymentId).stream()
                .map(PaymentTimelineResponse::from)
                .toList();
    }

    /**
     * Rehydrates an aggregate through an optional historical version.
     *
     * @param paymentId payment identifier
     * @param toVersion requested version, or {@code null} for latest
     * @return historical aggregate state
     */
    public PaymentRehydrationResponse rehydrate(UUID paymentId, Long toVersion) {
        final List<PaymentEvent> currentEvents = eventStore.findByPaymentId(paymentId);
        if (currentEvents.isEmpty()) {
            throw new PaymentNotFoundException(paymentId);
        }
        final long currentVersion = currentEvents.size();
        final long requestedVersion = toVersion == null ? currentVersion : toVersion;
        if (requestedVersion < 1 || requestedVersion > currentVersion) {
            throw new DomainInvariantException(
                    "INVALID_AGGREGATE_VERSION",
                    "toVersion must be between 1 and " + currentVersion);
        }
        final List<PaymentEvent> eventPrefix = eventStore.findByPaymentIdToVersion(
                paymentId,
                requestedVersion);
        return new PaymentRehydrationResponse(
                requestedVersion,
                currentVersion,
                PaymentResponse.from(PaymentIntent.rehydrate(eventPrefix)),
                eventPrefix.stream().map(event -> event.getClass().getSimpleName()).toList());
    }

    /**
     * Lists the projected settlement ledger.
     *
     * @return daily ledger rows
     */
    public List<DailyLedgerResponse> findLedger() {
        return projectionRepository.findLedger().stream()
                .map(DailyLedgerResponse::from)
                .toList();
    }
}
