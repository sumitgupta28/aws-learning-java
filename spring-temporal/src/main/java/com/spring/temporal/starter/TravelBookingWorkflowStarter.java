package com.spring.temporal.starter;

import com.spring.temporal.config.TemporalConfig;
import com.spring.temporal.dto.TravelRequest;
import com.spring.temporal.workflow.TravelWorkflow;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import org.springframework.stereotype.Component;

@Component
public class TravelBookingWorkflowStarter {

    private final WorkflowClient client;

    public TravelBookingWorkflowStarter(WorkflowClient client) {
        this.client = client;
    }

    /**
     * Starts the booking workflow asynchronously.
     *
     * @return the workflow ID
     * @throws io.temporal.client.WorkflowExecutionAlreadyStarted if a booking for this user is still running
     */
    public String startWorkflow(TravelRequest travelRequest) {
        String workflowId = workflowId(travelRequest.getUserId());

        TravelWorkflow workflow = client.newWorkflowStub(
                TravelWorkflow.class,
                WorkflowOptions.newBuilder()
                        .setTaskQueue(TemporalConfig.TASK_QUEUE)
                        .setWorkflowId(workflowId)
                        .build()
        );

        WorkflowClient.start(workflow::bookTrip, travelRequest);
        return workflowId;
    }

    /**
     * Sends the user confirmation signal to the running booking workflow.
     *
     * @throws io.temporal.client.WorkflowNotFoundException if no booking for this user is running
     */
    public void sendConfirmationSignal(String userId) {
        TravelWorkflow workflow = client.newWorkflowStub(TravelWorkflow.class, workflowId(userId));
        workflow.sendConfirmationSignal();
    }

    public static String workflowId(String userId) {
        return "travel_" + userId;
    }
}
