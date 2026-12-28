package com.example.kubernetesprobs.service;

import com.example.kubernetesprobs.exceptions.InvalidDependencyStateException;
import com.example.kubernetesprobs.model.DependencyState;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Owns the simulated downstream dependency state for this pod.
 */
@Service
public class DependencyStateService {

    private final AtomicReference<DependencyState> state = new AtomicReference<>(DependencyState.UP);

    /**
     * Returns the current simulated dependency state.
     *
     * @return current state
     */
    public DependencyState currentState() {
        return state.get();
    }

    /**
     * Updates the simulated dependency state.
     *
     * @param requestedState requested state name
     * @return accepted state
     */
    public DependencyState update(final String requestedState) {
        final DependencyState updatedState;
        try {
            updatedState = DependencyState.valueOf(requestedState);
        } catch (final IllegalArgumentException | NullPointerException exception) {
            throw new InvalidDependencyStateException(requestedState);
        }

        state.set(updatedState);
        return updatedState;
    }
}
