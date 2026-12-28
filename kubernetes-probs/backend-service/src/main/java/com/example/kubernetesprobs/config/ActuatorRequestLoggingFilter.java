package com.example.kubernetesprobs.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

/**
 * Logs every completed request to Spring Boot Actuator management endpoints.
 */
@Component
public class ActuatorRequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(ActuatorRequestLoggingFilter.class);
    private static final String ACTUATOR_PATH = "/actuator";

    /**
     * Prevents the filter from processing paths outside the Actuator namespace.
     *
     * @param request current request
     * @return whether the filter should skip this request
     */
    @Override
    protected boolean shouldNotFilter(final HttpServletRequest request) {
        final String requestUri = request.getRequestURI();
        return !ACTUATOR_PATH.equals(requestUri) && !requestUri.startsWith(ACTUATOR_PATH + "/");
    }

    /**
     * Invokes the remaining chain and logs the completed request status and duration.
     *
     * @param request current request
     * @param response current response
     * @param filterChain remaining servlet filters
     * @throws ServletException if request processing fails
     * @throws IOException if request processing performs invalid I/O
     */
    @Override
    protected void doFilterInternal(
            final HttpServletRequest request,
            final HttpServletResponse response,
            final FilterChain filterChain) throws ServletException, IOException {
        final long startedAt = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            final long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
            logCompletedRequest(request, response, durationMs);
        }
    }

    private void logCompletedRequest(
            final HttpServletRequest request,
            final HttpServletResponse response,
            final long durationMs) {
        final int status = response.getStatus();
        final String message = "ACTUATOR_REQUEST timestamp={} method={} uri={} status={} durationMs={}";
        final Object[] values = {
                Instant.now(),
                request.getMethod(),
                request.getRequestURI(),
                status,
                durationMs
        };

        if (status >= 200 && status < 300) {
            LOGGER.info(message, values);
        } else {
            LOGGER.warn(message, values);
        }
    }
}
