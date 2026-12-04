package com.example.order.dto;

/** REST-facing mirror of the proto enum; the UI picks one per order. */
public enum SimulationMode {
    APPROVE,
    DECLINE,
    SIMULATE_TIMEOUT,
    SIMULATE_UNAVAILABLE
}
