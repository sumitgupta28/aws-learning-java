package com.spring.temporal.controller;

import io.temporal.client.WorkflowExecutionAlreadyStarted;
import io.temporal.client.WorkflowNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps Temporal client errors to RFC 7807 problem responses.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(WorkflowExecutionAlreadyStarted.class)
    public ProblemDetail alreadyStarted(WorkflowExecutionAlreadyStarted e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "A booking is already in progress: " + e.getExecution().getWorkflowId());
        problem.setTitle("Booking already in progress");
        return problem;
    }

    @ExceptionHandler(WorkflowNotFoundException.class)
    public ProblemDetail notFound(WorkflowNotFoundException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND,
                "No running booking found: " + e.getExecution().getWorkflowId());
        problem.setTitle("Booking not found");
        return problem;
    }
}
