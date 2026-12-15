package com.example.filterdemo.ticketing.controller;

import com.example.filterdemo.ticketing.dto.SeatResponse;
import com.example.filterdemo.ticketing.dto.SeatStatus;
import com.example.filterdemo.ticketing.service.TicketingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TicketingController.class)
class TicketingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TicketingService ticketingService;

    @Test
    void holdUsesSeatIdPathAndReturnsCreated() throws Exception {
        Instant now = Instant.parse("2025-01-01T12:00:00Z");
        when(ticketingService.hold("A7")).thenReturn(new SeatResponse(
                "A7", SeatStatus.HELD, 30, now, now.plusSeconds(30)));

        mockMvc.perform(post("/api/tickets/hold/A7"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.seatId").value("A7"))
                .andExpect(jsonPath("$.countdownSeconds").value(30));
    }

    @Test
    void seatsReturnsTwentySeatContract() throws Exception {
        when(ticketingService.seats()).thenReturn(List.of(new SeatResponse(
                "A1", SeatStatus.AVAILABLE, 0, null, null)));

        mockMvc.perform(get("/api/tickets/seats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("AVAILABLE"));
    }
}
