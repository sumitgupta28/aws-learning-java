package com.example.paginationlab.dto;

import java.time.Instant;

/** Result of a simulated live insert. */
public record SimulateInsertResponse(Long id, String message, Instant createdAt) {
}
