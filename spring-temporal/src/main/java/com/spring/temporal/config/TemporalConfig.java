package com.spring.temporal.config;

import com.spring.temporal.activities.TravelActivities;
import com.spring.temporal.workflow.TravelWorkflowImpl;
import io.temporal.client.WorkflowClient;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the Temporal client and worker as Spring beans.
 * <p>
 * Lifecycle is handled by Spring: the worker factory is started once the bean is created and shut down (before the
 * client and service stubs it depends on) when the context closes.
 */
@Configuration
public class TemporalConfig {

    public static final String TASK_QUEUE = "TRAVEL_TASK_QUEUE";

    /**
     * gRPC connection to the Temporal frontend service.
     */
    @Bean(destroyMethod = "shutdown")
    public WorkflowServiceStubs serviceStubs(@Value("${temporal.target:127.0.0.1:7233}") String target) {
        return WorkflowServiceStubs.newServiceStubs(
                WorkflowServiceStubsOptions.newBuilder()
                        .setTarget(target)
                        .build());
    }

    /**
     * Client used to start workflows and send signals (default namespace).
     */
    @Bean
    public WorkflowClient workflowClient(WorkflowServiceStubs serviceStubs) {
        return WorkflowClient.newInstance(serviceStubs);
    }

    /**
     * Worker polling {@link #TASK_QUEUE}. Workflow instances are created by Temporal; activities are the Spring bean,
     * so they can use injected dependencies and configuration.
     */
    @Bean(initMethod = "start", destroyMethod = "shutdown")
    public WorkerFactory workerFactory(WorkflowClient workflowClient, TravelActivities travelActivities) {
        WorkerFactory factory = WorkerFactory.newInstance(workflowClient);

        Worker worker = factory.newWorker(TASK_QUEUE);
        worker.registerWorkflowImplementationTypes(TravelWorkflowImpl.class);
        worker.registerActivitiesImplementations(travelActivities);

        return factory;
    }
}
