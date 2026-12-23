package com.example.eventsourcedpayment.service;

import com.example.eventsourcedpayment.repository.PaymentProjectionRepository;
import com.example.eventsourcedpayment.repository.PostgresEventStore;
import com.example.eventsourcedpayment.repository.ProjectionCheckpoint;
import com.example.eventsourcedpayment.repository.ProjectionCheckpointRepository;
import com.example.eventsourcedpayment.repository.StoredPaymentEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

/**
 * Projects ordered event-store events into CQRS read models.
 */
@Service
@Transactional(readOnly = true)
public class PaymentProjectionService {

    private final PostgresEventStore eventStore;
    private final ProjectionCheckpointRepository checkpointRepository;
    private final PaymentProjectionRepository projectionRepository;
    private final Clock clock;
    private final int batchSize;
    private final boolean enabled;

    /**
     * Creates the projection service.
     *
     * @param eventStore immutable event source
     * @param checkpointRepository ordered checkpoint persistence
     * @param projectionRepository projection read-model persistence
     * @param clock projector clock
     * @param batchSize projection batch size
     * @param enabled scheduled polling switch
     */
    public PaymentProjectionService(
            PostgresEventStore eventStore,
            ProjectionCheckpointRepository checkpointRepository,
            PaymentProjectionRepository projectionRepository,
            Clock clock,
            @Value("${app.projection.batch-size:100}") int batchSize,
            @Value("${app.projection.enabled:true}") boolean enabled) {
        this.eventStore = eventStore;
        this.checkpointRepository = checkpointRepository;
        this.projectionRepository = projectionRepository;
        this.clock = clock;
        this.batchSize = batchSize;
        this.enabled = enabled;
    }

    /**
     * Runs the scheduled projection poll when enabled.
     */
    @Scheduled(fixedDelayString = "${app.projection.poll-interval:1s}")
    @Transactional
    public void scheduledProjection() {
        if (enabled) {
            projectNextBatch();
        }
    }

    /**
     * Applies the next ordered event batch.
     *
     * @return number of event positions processed
     */
    @Transactional
    public int projectNextBatch() {
        final ProjectionCheckpoint checkpoint = checkpointRepository.lock();
        return applyBatch(checkpoint.lastGlobalPosition());
    }

    /**
     * Clears read projections and replays the immutable event store from position zero.
     *
     * @return number of event positions rebuilt
     */
    @Transactional
    public int rebuild() {
        checkpointRepository.lock();
        projectionRepository.clearForRebuild();
        checkpointRepository.update(0, clock.instant());
        long position = 0;
        int processed = 0;
        while (true) {
            final int count = applyBatch(position);
            if (count == 0) {
                return processed;
            }
            position = checkpointRepository.lock().lastGlobalPosition();
            processed += count;
        }
    }

    private int applyBatch(long afterPosition) {
        final List<StoredPaymentEvent> events = eventStore.findAfter(afterPosition, batchSize);
        if (events.isEmpty()) {
            return 0;
        }
        for (StoredPaymentEvent event : events) {
            if (projectionRepository.claimEvent(event)) {
                projectionRepository.apply(event);
            }
        }
        checkpointRepository.update(events.getLast().globalPosition(), clock.instant());
        return events.size();
    }
}
