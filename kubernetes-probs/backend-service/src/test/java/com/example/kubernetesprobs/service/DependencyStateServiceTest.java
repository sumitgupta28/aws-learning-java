package com.example.kubernetesprobs.service;

import com.example.kubernetesprobs.exceptions.InvalidDependencyStateException;
import com.example.kubernetesprobs.model.DependencyState;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DependencyStateServiceTest {

    @Test
    void startsHealthyAndCanBeToggled() {
        final DependencyStateService service = new DependencyStateService();

        assertThat(service.currentState()).isEqualTo(DependencyState.UP);
        assertThat(service.update("DOWN")).isEqualTo(DependencyState.DOWN);
        assertThat(service.currentState()).isEqualTo(DependencyState.DOWN);
        assertThat(service.update("UP")).isEqualTo(DependencyState.UP);
    }

    @Test
    void rejectsUnsupportedStates() {
        final DependencyStateService service = new DependencyStateService();

        assertThatThrownBy(() -> service.update("UNKNOWN"))
                .isInstanceOf(InvalidDependencyStateException.class)
                .hasMessageContaining("UNKNOWN");
    }
}
