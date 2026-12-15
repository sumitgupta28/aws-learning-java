package com.example.filterdemo.ticketing.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** User-visible state of a ticketing seat. */
@Schema(description = "Current reservation state")
public enum SeatStatus {
    /** The seat can be reserved. */
    AVAILABLE,
    /** The seat is temporarily reserved and may expire. */
    HELD,
    /** The seat has been permanently purchased. */
    SOLD
}
