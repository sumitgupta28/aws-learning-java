package com.example.kubernetesprobs.controller;

import com.example.kubernetesprobs.exceptions.GlobalExceptionHandler;
import com.example.kubernetesprobs.service.DependencyStateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DependencyControllerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new DependencyController(new DependencyStateService()))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void acceptsAStateChange() throws Exception {
        mockMvc.perform(put("/api/demo/dependency")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"state\":\"DOWN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("DOWN"));
    }

    @Test
    void rejectsAnUnsupportedState() throws Exception {
        mockMvc.perform(put("/api/demo/dependency")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"state\":\"UNKNOWN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }
}
