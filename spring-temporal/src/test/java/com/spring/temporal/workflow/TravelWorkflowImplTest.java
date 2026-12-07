package com.spring.temporal.workflow;

import com.spring.temporal.activities.TravelActivities;
import com.spring.temporal.config.TemporalConfig;
import com.spring.temporal.dto.TravelRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.withSettings;

class TravelWorkflowImplTest {

    private static final TravelRequest REQUEST = new TravelRequest("u1", "Paris", "2026-12-24");

    private TestWorkflowEnvironment env;
    private Worker worker;
    private WorkflowClient client;
    private TravelActivities activities;

    @BeforeEach
    void setUp() {
        env = TestWorkflowEnvironment.newInstance();
        worker = env.newWorker(TemporalConfig.TASK_QUEUE);
        worker.registerWorkflowImplementationTypes(TravelWorkflowImpl.class);
        client = env.getWorkflowClient();
        // Temporal inspects activity annotations, so the mock must not copy them from the interface.
        activities = mock(TravelActivities.class, withSettings().withoutAnnotations());
        worker.registerActivitiesImplementations(activities);
        env.start();
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private TravelWorkflow newWorkflow() {
        return client.newWorkflowStub(TravelWorkflow.class, WorkflowOptions.newBuilder()
                .setTaskQueue(TemporalConfig.TASK_QUEUE)
                .setWorkflowId("travel_u1")
                .build());
    }

    @Test
    void transportFailureCompensatesInReverseOrderAndFailsWorkflow() {
        doThrow(new RuntimeException("boom")).when(activities).arrangeTransport(any());

        TravelWorkflow workflow = newWorkflow();

        assertThatThrownBy(() -> workflow.bookTrip(REQUEST)).isInstanceOf(WorkflowFailedException.class);

        verify(activities, times(3)).arrangeTransport(any());
        InOrder inOrder = inOrder(activities);
        inOrder.verify(activities).cancelHotel(any());
        inOrder.verify(activities).cancelFlight(any());
        verify(activities, never()).cancelTransport(any());
        verify(activities, never()).confirmBooking(any());
        verify(activities, never()).cancelBooking(any());
    }

    @Test
    void confirmationSignalConfirmsBooking() {
        TravelWorkflow workflow = newWorkflow();
        WorkflowClient.start(workflow::bookTrip, REQUEST);

        env.sleep(Duration.ofSeconds(30));
        workflow.sendConfirmationSignal();
        WorkflowStub.fromTyped(workflow).getResult(Void.class);

        verify(activities).confirmBooking(any());
        verify(activities, never()).cancelBooking(any());
    }

    @Test
    void noConfirmationWithinTimeoutCancelsBooking() {
        TravelWorkflow workflow = newWorkflow();

        // Test environment skips time, so the 2-minute timer fires immediately.
        workflow.bookTrip(REQUEST);

        verify(activities).cancelBooking(any());
        verify(activities, never()).confirmBooking(any());
    }
}
