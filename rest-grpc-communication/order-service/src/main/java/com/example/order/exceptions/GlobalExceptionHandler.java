package com.example.order.exceptions;

import com.example.order.model.Order;
import java.net.URI;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Every error leaves as RFC 7807 ProblemDetail; gRPC status codes are translated to HTTP here. */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String TYPE_BASE = "https://example.com/problems/";

    @ExceptionHandler(PaymentProcessingException.class)
    ProblemDetail paymentFailed(PaymentProcessingException e) {
        HttpStatus status;
        String type;
        String title;
        if (e.declined()) {
            status = HttpStatus.PAYMENT_REQUIRED;
            type = "payment-declined";
            title = "Payment declined";
        } else {
            switch (e.getGrpcCode()) {
                case DEADLINE_EXCEEDED -> {
                    status = HttpStatus.GATEWAY_TIMEOUT;
                    type = "payment-timeout";
                    title = "Payment timed out";
                }
                case UNAVAILABLE -> {
                    status = HttpStatus.SERVICE_UNAVAILABLE;
                    type = "payment-unavailable";
                    title = "Payment service unavailable";
                }
                case INVALID_ARGUMENT -> {
                    status = HttpStatus.BAD_REQUEST;
                    type = "payment-invalid-request";
                    title = "Payment request rejected";
                }
                default -> {
                    status = HttpStatus.BAD_GATEWAY;
                    type = "payment-error";
                    title = "Payment call failed";
                }
            }
        }
        ProblemDetail problem = problem(status, type, title, e.getMessage());
        problem.setProperty("orderId", e.getOrderId());
        problem.setProperty("orderStatus", "FAILED");
        problem.setProperty("grpcStatus", e.declined() ? "OK" : e.getGrpcCode().name());
        problem.setProperty("attempts", e.getAttempts());
        problem.setProperty("latencyMs", e.getLatencyMs());
        return problem;
    }

    @ExceptionHandler(OrderNotFoundException.class)
    ProblemDetail notFound(OrderNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "order-not-found", "Order not found", e.getMessage());
    }

    @ExceptionHandler(InvalidOrderException.class)
    ProblemDetail invalidOrder(InvalidOrderException e) {
        return problem(HttpStatus.BAD_REQUEST, "invalid-order", "Invalid order", e.getMessage());
    }

    @ExceptionHandler(DataAccessException.class)
    ProblemDetail database(DataAccessException e) {
        log.error("Database error", e);
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "database-error", "Database unavailable",
                "The order database could not be reached");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "validation-error", "Validation failed",
                "Request has " + ex.getErrorCount() + " invalid field(s)");
        List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> Map.of("field", f.getField(),
                        "message", f.getDefaultMessage() == null ? "invalid" : f.getDefaultMessage()))
                .toList();
        problem.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(problem);
    }

    private static ProblemDetail problem(HttpStatus status, String type, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create(TYPE_BASE + type));
        problem.setTitle(title);
        return problem;
    }
}
