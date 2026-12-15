package com.example.filterdemo.ticketing.controller;

import com.example.filterdemo.common.RedisKeyView;
import com.example.filterdemo.ticketing.dto.SeatResponse;
import com.example.filterdemo.ticketing.service.TicketingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Exposes seat hold, release, confirmation, and inventory operations. */
@Slf4j
@Tag(name = "Ticketing", description = "Cuckoo-filter seat reservation demonstration")
@RestController
@RequestMapping("/api/tickets")
public class TicketingController {

    private final TicketingService ticketingService;

    /**
     * Creates the controller.
     *
     * @param ticketingService seat reservation service
     */
    public TicketingController(final TicketingService ticketingService) {
        this.ticketingService = ticketingService;
    }

    /**
     * Places a temporary hold on a seat.
     *
     * @param seatId seat identifier
     * @return held seat state
     */
    @Operation(summary = "Place a thirty-second seat hold")
    @ApiResponse(responseCode = "201", description = "Seat held")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/hold/{seatId}")
    public SeatResponse hold(@PathVariable final String seatId) {
        log.info("Requesting hold for seat {}", seatId);
        return ticketingService.hold(seatId);
    }

    /**
     * Releases a temporary seat hold.
     *
     * @param seatId held seat identifier
     * @return available seat state
     */
    @Operation(summary = "Release a temporary seat hold")
    @ApiResponse(responseCode = "200", description = "Seat hold released")
    @DeleteMapping("/release/{seatId}")
    public SeatResponse release(@PathVariable final String seatId) {
        log.info("Requesting release for seat {}", seatId);
        return ticketingService.release(seatId);
    }

    /**
     * Confirms a temporary hold as sold.
     *
     * @param seatId held seat identifier
     * @return sold seat state
     */
    @Operation(summary = "Confirm a temporary seat hold")
    @ApiResponse(responseCode = "200", description = "Seat sold")
    @PostMapping("/confirm/{seatId}")
    public SeatResponse confirm(@PathVariable final String seatId) {
        log.info("Requesting confirmation for seat {}", seatId);
        return ticketingService.confirm(seatId);
    }

    /**
     * Returns all twenty seat states.
     *
     * @return ordered seat snapshots
     */
    @Operation(summary = "List all twenty seats")
    @ApiResponse(responseCode = "200", description = "Current seat inventory")
    @GetMapping("/seats")
    public List<SeatResponse> seats() {
        return ticketingService.seats();
    }

    /**
     * Returns a read-only view of the Redis data that manages the Cuckoo filter.
     *
     * @return Redis key snapshots
     */
    @Operation(summary = "Inspect the Redis keys backing the Cuckoo filter")
    @ApiResponse(responseCode = "200", description = "Redis key snapshots")
    @GetMapping("/redis")
    public List<RedisKeyView> redisState() {
        return ticketingService.redisState();
    }
}
