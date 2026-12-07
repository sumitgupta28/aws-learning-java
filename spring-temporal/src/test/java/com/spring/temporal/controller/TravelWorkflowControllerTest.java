package com.spring.temporal.controller;

import com.spring.temporal.starter.TravelBookingWorkflowStarter;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.client.WorkflowExecutionAlreadyStarted;
import io.temporal.client.WorkflowNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TravelWorkflowController.class)
class TravelWorkflowControllerTest {

    private static final String BODY = """
            {"userId":"u1","destination":"Paris","travelDate":"2026-12-24"}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private TravelBookingWorkflowStarter starter;

    @Test
    void bookStartsWorkflow() throws Exception {
        when(starter.startWorkflow(any())).thenReturn("travel_u1");

        mvc.perform(post("/travel/book").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk());

        verify(starter).startWorkflow(any());
    }

    @Test
    void bookWhileRunningReturnsConflict() throws Exception {
        when(starter.startWorkflow(any())).thenThrow(new WorkflowExecutionAlreadyStarted(
                execution(), "TravelWorkflow", null));

        mvc.perform(post("/travel/book").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Booking already in progress"));
    }

    @Test
    void confirmReadsUserIdFromPath() throws Exception {
        mvc.perform(post("/travel/confirm/u1"))
                .andExpect(status().isOk());

        verify(starter).sendConfirmationSignal("u1");
    }

    @Test
    void confirmWithoutRunningWorkflowReturnsNotFound() throws Exception {
        doThrow(new WorkflowNotFoundException(execution(), "TravelWorkflow", null))
                .when(starter).sendConfirmationSignal("u1");

        mvc.perform(post("/travel/confirm/u1"))
                .andExpect(status().isNotFound());
    }

    private static WorkflowExecution execution() {
        return WorkflowExecution.newBuilder().setWorkflowId("travel_u1").build();
    }
}
