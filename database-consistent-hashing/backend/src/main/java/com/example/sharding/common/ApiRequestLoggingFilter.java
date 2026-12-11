package com.example.sharding.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import com.example.sharding.config.AppProperties;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Logs the method, endpoint, status and duration of every backend API request. */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ApiRequestLoggingFilter extends OncePerRequestFilter {

    private static final String REQUEST_ID = "requestId";
    private final List<String> excludedPaths;

    /**
     * Creates the request logging filter.
     *
     * @param properties bound application properties
     */
    public ApiRequestLoggingFilter(final AppProperties properties) {
        this.excludedPaths = Stream.ofNullable(properties.apiRequestLogging())
                .map(AppProperties.ApiRequestLogging::excludedPaths)
                .filter(Objects::nonNull)
                .findFirst()
                .orElseGet(List::of);
    }

    @Override
    protected boolean shouldNotFilter(final HttpServletRequest request) {
        final String requestPath = request.getRequestURI();
        return !requestPath.startsWith("/api/") || excludedPaths.contains(requestPath);
    }

    @Override
    protected void doFilterInternal(
            final HttpServletRequest request,
            final HttpServletResponse response,
            final FilterChain filterChain) throws ServletException, IOException {
        final String requestId = UUID.randomUUID().toString();
        final long startedAt = System.nanoTime();
        MDC.put(REQUEST_ID, requestId);
        response.setHeader("X-Request-Id", requestId);
        try {
            log.info("API request started: method={} path={} query={}",
                    request.getMethod(), request.getRequestURI(), request.getQueryString());
            filterChain.doFilter(request, response);
            log.info("API request completed: method={} path={} status={} durationMs={}",
                    request.getMethod(), request.getRequestURI(), response.getStatus(), elapsedMillis(startedAt));
        } catch (ServletException | IOException | RuntimeException exception) {
            log.error("API request failed: method={} path={} status={} durationMs={}",
                    request.getMethod(), request.getRequestURI(), response.getStatus(), elapsedMillis(startedAt), exception);
            throw exception;
        } finally {
            MDC.remove(REQUEST_ID);
        }
    }

    private long elapsedMillis(final long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}
