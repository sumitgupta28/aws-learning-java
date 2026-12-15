package com.example.filterdemo.fintech.controller;

import com.example.filterdemo.fintech.dto.BlockResponse;
import com.example.filterdemo.fintech.dto.FilterStatus;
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
        when(screeningService.screen("merchant-1", "hash-1"))
                .thenReturn(new ScreenResponse(true, "AUTHORIZED"));

        mockMvc.perform(post("/api/fintech/screen")
                        .contentType(APPLICATION_JSON)
                        .content("{\"merchantId\":\"merchant-1\",\"cardHash\":\"hash-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authorized").value(true))
                .andExpect(jsonPath("$.reason").value("AUTHORIZED"));
    }

    @Test
    void blockAcceptsEitherItem() throws Exception {
        when(screeningService.block(null, "hash-1")).thenReturn(new BlockResponse(null, "hash-1", true));

        mockMvc.perform(post("/api/fintech/block")
                        .contentType(APPLICATION_JSON)
                        .content("{\"cardHash\":\"hash-1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.added").value(true));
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
        when(screeningService.screen("merchant-1", "hash-1")).thenThrow(new RedisException("unavailable"));
        mockMvc.perform(post("/api/fintech/screen")
                        .contentType(APPLICATION_JSON)
                        .content("{\"merchantId\":\"merchant-1\",\"cardHash\":\"hash-1\"}"))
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
