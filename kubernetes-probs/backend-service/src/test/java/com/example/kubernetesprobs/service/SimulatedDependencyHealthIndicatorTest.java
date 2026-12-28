package com.example.kubernetesprobs.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SimulatedDependencyHealthIndicatorTest {

    @Test
    void followsSimulatedDependencyState() {
        final DependencyStateService service = new DependencyStateService();
        final SimulatedDependencyHealthIndicator indicator =
                new SimulatedDependencyHealthIndicator(service);

        assertThat(indicator.health().getStatus().getCode()).isEqualTo("UP");

        service.update("DOWN");

        assertThat(indicator.health().getStatus().getCode()).isEqualTo("DOWN");
    }
}
