package com.example.filterdemo.fintech.controller;

import com.example.filterdemo.fintech.dto.BlockResponse;
import com.example.filterdemo.fintech.dto.FilterStatus;
import com.example.filterdemo.fintech.dto.RemovalResponse;
import com.example.filterdemo.fintech.dto.ScreenResponse;
import com.example.filterdemo.fintech.service.FintechScreeningService;
import org.junit.jupiter.api.Test;
import org.redisson.client.RedisException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FintechController.class)
class FintechControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FintechScreeningService screeningService;

    @Test
    void screenReturnsAuthorizationDecision() throws Exception {
        when(screeningService.screen("merchant-1", "4242424242424242"))
                .thenReturn(new ScreenResponse(true, "AUTHORIZED"));

        mockMvc.perform(post("/api/fintech/screen")
                        .contentType(APPLICATION_JSON)
                        .content("{\"merchantId\":\"merchant-1\",\"cardNumber\":\"4242424242424242\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authorized").value(true))
                .andExpect(jsonPath("$.reason").value("AUTHORIZED"));
    }

    @Test
    void blockAcceptsEitherItem() throws Exception {
        when(screeningService.block(null, "5555555555554444"))
                .thenReturn(new BlockResponse(null, "5555555555554444", true));

        mockMvc.perform(post("/api/fintech/block")
                        .contentType(APPLICATION_JSON)
                        .content("{\"cardNumber\":\"5555555555554444\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.added").value(true));
    }

    @Test
    void removeAcceptsEitherItem() throws Exception {
        when(screeningService.remove(null, "5555555555554444"))
                .thenReturn(new RemovalResponse(null, "5555555555554444", true));

        mockMvc.perform(delete("/api/fintech/block")
                        .contentType(APPLICATION_JSON)
                        .content("{\"cardNumber\":\"5555555555554444\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.removed").value(true));
    }

    @Test
    void statusReturnsContentsAndApproximateCount() throws Exception {
        when(screeningService.status()).thenReturn(new FilterStatus(List.of("merchant:seed"), List.of(), 1));

        mockMvc.perform(get("/api/fintech/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seededItems[0]").value("merchant:seed"))
                .andExpect(jsonPath("$.approximateElementCount").value(1));
    }

    @Test
    void screeningReturnsServiceUnavailableWhenRedisFails() throws Exception {
        when(screeningService.screen("merchant-1", "4242424242424242")).thenThrow(new RedisException("unavailable"));
        mockMvc.perform(post("/api/fintech/screen")
                        .contentType(APPLICATION_JSON)
                        .content("{\"merchantId\":\"merchant-1\",\"cardNumber\":\"4242424242424242\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.title").value("Storage unavailable"));
    }

    @Test
    void missingScreenFieldReturnsProblemDetail() throws Exception {
        mockMvc.perform(post("/api/fintech/screen")
                        .contentType(APPLICATION_JSON)
                        .content("{\"merchantId\":\"merchant-1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"));
    }
}
