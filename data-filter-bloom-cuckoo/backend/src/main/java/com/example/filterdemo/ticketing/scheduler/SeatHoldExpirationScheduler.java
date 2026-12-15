package com.example.filterdemo.ticketing.scheduler;

import com.example.filterdemo.ticketing.service.TicketingService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Schedules Cuckoo-filter cleanup for expired temporary seat holds. */
@Component
public class SeatHoldExpirationScheduler {

    private final TicketingService ticketingService;

    /**
     * Creates the hold expiration scheduler.
     *
     * @param ticketingService seat hold service
     */
    public SeatHoldExpirationScheduler(final TicketingService ticketingService) {
        this.ticketingService = ticketingService;
    }

    /** Removes expired seat holds every five seconds. */
    @Scheduled(fixedRate = 5_000)
    public void expireSeatHolds() {
        ticketingService.expireHolds();
    }
}
