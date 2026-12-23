package com.example.eventsourcedpayment.controller;

import com.example.eventsourcedpayment.dto.OperationCountResponse;
import com.example.eventsourcedpayment.dto.OutboxEventResponse;
import com.example.eventsourcedpayment.dto.ProjectionCheckpointResponse;
import com.example.eventsourcedpayment.dto.SimulateOutboxFailureRequest;
import com.example.eventsourcedpayment.model.OutboxStatus;
import com.example.eventsourcedpayment.repository.OutboxRepository;
import com.example.eventsourcedpayment.repository.PostgresEventStore;
import com.example.eventsourcedpayment.repository.ProjectionCheckpointRepository;
import com.example.eventsourcedpayment.service.OutboxRelayService;
import com.example.eventsourcedpayment.service.PaymentProjectionService;
import com.example.eventsourcedpayment.service.SampleDataService;
import com.example.eventsourcedpayment.service.SimulatedEventDispatcher;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Exposes relay, outbox, and projection administration.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final OutboxRepository outboxRepository;
    private final OutboxRelayService outboxRelayService;
    private final SimulatedEventDispatcher dispatcher;
    private final PaymentProjectionService projectionService;
    private final ProjectionCheckpointRepository checkpointRepository;
    private final PostgresEventStore eventStore;
    private final SampleDataService sampleDataService;

    /**
     * Creates the administration controller.
     *
     * @param outboxRepository outbox inspection repository
     * @param outboxRelayService manual relay service
     * @param dispatcher simulated failure controller
     * @param projectionService projection worker and rebuild service
     * @param checkpointRepository projection checkpoint repository
     * @param eventStore immutable event store
     * @param sampleDataService demonstration data seeder
     */
    public AdminController(
            OutboxRepository outboxRepository,
            OutboxRelayService outboxRelayService,
            SimulatedEventDispatcher dispatcher,
            PaymentProjectionService projectionService,
            ProjectionCheckpointRepository checkpointRepository,
            PostgresEventStore eventStore,
            SampleDataService sampleDataService) {
        this.outboxRepository = outboxRepository;
        this.outboxRelayService = outboxRelayService;
        this.dispatcher = dispatcher;
        this.projectionService = projectionService;
        this.checkpointRepository = checkpointRepository;
        this.eventStore = eventStore;
        this.sampleDataService = sampleDataService;
    }

    /**
     * Lists outbox state, optionally filtered by delivery status.
     *
     * @param status optional status filter
     * @return outbox rows
     */
    @GetMapping("/outbox")
    @Operation(summary = "Inspect outbox rows")
    @ApiResponse(responseCode = "200", description = "Outbox delivery state")
    public List<OutboxEventResponse> outbox(@RequestParam(required = false) OutboxStatus status) {
        return outboxRepository.findAll(status).stream()
                .map(OutboxEventResponse::from)
                .toList();
    }

    /**
     * Runs one relay batch immediately.
     *
     * @return processed row count
     */
    @PostMapping("/outbox/relay-now")
    @Operation(summary = "Run the outbox relay immediately")
    @ApiResponse(responseCode = "200", description = "Relay batch processed")
    public OperationCountResponse relayNow() {
        return new OperationCountResponse("outbox-relay", outboxRelayService.relayNow());
    }

    /**
     * Enables or disables simulated downstream delivery failures.
     *
     * @param request failure configuration
     * @return resulting simulation state
     */
    @PostMapping("/outbox/simulate-failure")
    @Operation(summary = "Configure simulated downstream failure")
    @ApiResponse(responseCode = "200", description = "Failure simulation configured")
    public SimulateOutboxFailureRequest simulateFailure(
            @RequestBody SimulateOutboxFailureRequest request) {
        final int failureCount = request.failureCount() == null ? -1 : request.failureCount();
        dispatcher.configureFailures(request.enabled(), failureCount);
        return new SimulateOutboxFailureRequest(dispatcher.failureEnabled(), failureCount);
    }

    /**
     * Rebuilds all projections from the event log.
     *
     * @return rebuilt event count
     */
    @PostMapping("/projections/rebuild")
    @Operation(summary = "Rebuild all payment projections")
    @ApiResponse(responseCode = "200", description = "Projection rebuild completed")
    public OperationCountResponse rebuild() {
        return new OperationCountResponse("projection-rebuild", projectionService.rebuild());
    }

    /**
     * Reports projection progress and lag.
     *
     * @return checkpoint state
     */
    @GetMapping("/projections/checkpoint")
    @Operation(summary = "Get projection checkpoint")
    @ApiResponse(responseCode = "200", description = "Projection checkpoint and lag")
    public ProjectionCheckpointResponse checkpoint() {
        return ProjectionCheckpointResponse.from(
                checkpointRepository.find(),
                eventStore.latestGlobalPosition());
    }

    /**
     * Seeds deterministic lifecycle examples without duplicate keys.
     *
     * @return number of new sample payment aggregates
     */
    @PostMapping("/seed")
    @Operation(summary = "Seed sample payment lifecycle data")
    @ApiResponse(responseCode = "200", description = "Sample data created or already present")
    public OperationCountResponse seed() {
        return new OperationCountResponse("sample-data", sampleDataService.seed());
    }
}
