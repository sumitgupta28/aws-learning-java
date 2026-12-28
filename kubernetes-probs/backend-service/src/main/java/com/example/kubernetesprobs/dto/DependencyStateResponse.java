package com.example.kubernetesprobs.dto;

import com.example.kubernetesprobs.model.DependencyState;

/**
 * Response containing the current pod-local simulated dependency state.
 *
 * @param state current dependency state
 */
public record DependencyStateResponse(DependencyState state) {
}
