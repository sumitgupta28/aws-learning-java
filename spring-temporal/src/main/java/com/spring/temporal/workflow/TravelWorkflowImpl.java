package com.spring.temporal.workflow;

import com.spring.temporal.activities.TravelActivities;
import com.spring.temporal.dto.TravelRequest;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.workflow.Saga;
import io.temporal.workflow.Workflow;
import org.slf4j.Logger;

import java.time.Duration;

/**
 * Trip booking Saga. Not a Spring bean: Temporal creates one instance per workflow execution.
 */
public class TravelWorkflowImpl implements TravelWorkflow {

    // Replay-aware logger: suppresses duplicate log lines while Temporal replays workflow history.
    private static final Logger log = Workflow.getLogger(TravelWorkflowImpl.class);

    public static final Duration CONFIRMATION_TIMEOUT = Duration.ofMinutes(2);

    private final TravelActivities activities = Workflow.newActivityStub(TravelActivities.class,
            ActivityOptions.newBuilder()
                    .setRetryOptions(RetryOptions.newBuilder()
                            .setMaximumAttempts(3)
                            .build())
                    .setStartToCloseTimeout(Duration.ofSeconds(10))
                    .build());

    private boolean isUserConfirmed = false;

    @Override
    public void sendConfirmationSignal() {
        log.info("📩 Received user confirmation signal.");
        isUserConfirmed = true;
    }

    @Override
    public void bookTrip(TravelRequest travelRequest) {

        log.info("🚀 Starting travel booking for user: {}", travelRequest.getUserId());

        Saga saga = new Saga(new Saga.Options.Builder()
                .setParallelCompensation(false)
                .build());

        try {
            activities.bookFlight(travelRequest);
            saga.addCompensation(() -> activities.cancelFlight(travelRequest));

            activities.bookHotel(travelRequest);
            saga.addCompensation(() -> activities.cancelHotel(travelRequest));

            activities.arrangeTransport(travelRequest);
            saga.addCompensation(() -> activities.cancelTransport(travelRequest));
        } catch (ActivityFailure e) {
            log.error("❌ Error during travel booking for user: {}. Initiating compensation.",
                    travelRequest.getUserId());
            saga.compensate();
            // Rethrowing a Temporal failure fails the workflow, so it shows as Failed (not Completed) in the UI.
            throw e;
        }

        log.info("⏳ Waiting for user confirmation for {}...", CONFIRMATION_TIMEOUT);

        boolean isConfirmed = Workflow.await(CONFIRMATION_TIMEOUT, () -> isUserConfirmed);

        if (isConfirmed) {
            log.info("✅ User confirmed the booking: {}", travelRequest.getUserId());
            activities.confirmBooking(travelRequest);
        } else {
            log.info("🛑 User did not confirm within {}, cancelling the booking for user: {}",
                    CONFIRMATION_TIMEOUT, travelRequest.getUserId());
            activities.cancelBooking(travelRequest);
        }

        log.info("✅ Travel booking completed for user: {}", travelRequest.getUserId());
    }
}
