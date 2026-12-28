package com.example.kubernetesprobs.service;

import com.example.kubernetesprobs.model.DependencyState;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Reports the simulated downstream dependency state to Actuator readiness.
 */
@Component("simulatedDependency")
public class SimulatedDependencyHealthIndicator implements HealthIndicator {

    private final DependencyStateService dependencyStateService;

    /**
     * Creates the readiness contributor.
     *
     * @param dependencyStateService simulated dependency state service
     */
    public SimulatedDependencyHealthIndicator(final DependencyStateService dependencyStateService) {
        this.dependencyStateService = dependencyStateService;
    }

    /**
     * Builds a health result from the current simulated dependency state.
     *
     * @return Actuator health result
     */
    @Override
    public Health health() {
        final DependencyState state = dependencyStateService.currentState();
        return state == DependencyState.UP ? Health.up().build() : Health.down().build();
    }
}
