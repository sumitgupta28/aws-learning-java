package com.example.kubernetesprobs.controller;

import com.example.kubernetesprobs.dto.DependencyStateRequest;
import com.example.kubernetesprobs.dto.DependencyStateResponse;
import com.example.kubernetesprobs.service.DependencyStateService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controls the pod-local dependency state used by readiness checks.
 */
@RestController
@RequestMapping("/api/demo/dependency")
public class DependencyController {

    private final DependencyStateService dependencyStateService;

    /**
     * Creates the dependency demo controller.
     *
     * @param dependencyStateService dependency state service
     */
    public DependencyController(final DependencyStateService dependencyStateService) {
        this.dependencyStateService = dependencyStateService;
    }

    /**
     * Returns the state on this pod.
     *
     * @return current dependency state
     */
    @GetMapping
    public DependencyStateResponse getState() {
        return new DependencyStateResponse(dependencyStateService.currentState());
    }

    /**
     * Changes the simulated dependency state on this pod.
     *
     * @param request requested dependency state
     * @return accepted dependency state
     */
    @PutMapping
    public DependencyStateResponse updateState(
            @Valid @RequestBody final DependencyStateRequest request) {
        return new DependencyStateResponse(dependencyStateService.update(request.state()));
    }
}
