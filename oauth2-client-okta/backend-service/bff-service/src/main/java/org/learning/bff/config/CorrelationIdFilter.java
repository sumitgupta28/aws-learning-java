package org.learning.bff.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Adds a bounded correlation ID to logs and BFF responses. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class CorrelationIdFilter extends OncePerRequestFilter {

  static final String HEADER = "X-Correlation-Id";
  static final String MDC_KEY = "correlationId";

  private static final int MAX_LENGTH = 80;
  private static final Pattern SAFE_VALUE = Pattern.compile("[A-Za-z0-9._:-]+");

  @Override
  protected void doFilterInternal(
      final HttpServletRequest request,
      final HttpServletResponse response,
      final FilterChain filterChain)
      throws ServletException, IOException {
    final String incoming = request.getHeader(HEADER);
    final String correlationId =
        incoming != null
                && incoming.length() <= MAX_LENGTH
                && SAFE_VALUE.matcher(incoming).matches()
            ? incoming
            : UUID.randomUUID().toString();
    MDC.put(MDC_KEY, correlationId);
    response.setHeader(HEADER, correlationId);
    try {
      filterChain.doFilter(request, response);
      if (request.getRequestURI().startsWith("/api/")
          || request.getRequestURI().startsWith("/login/oauth2/")) {
        log.info(
            "BFF request completed method={} path={} status={} authenticated={} sessionCookiePresent={}",
            request.getMethod(),
            request.getRequestURI(),
            response.getStatus(),
            SecurityContextHolder.getContext().getAuthentication() != null
                && SecurityContextHolder.getContext().getAuthentication().isAuthenticated(),
            hasSessionCookie(request));
      }
    } finally {
      MDC.remove(MDC_KEY);
    }
  }

  private boolean hasSessionCookie(final HttpServletRequest request) {
    final var cookies = request.getCookies();
    if (cookies == null) {
      return false;
    }
    for (final var cookie : cookies) {
      if ("JSESSIONID".equals(cookie.getName())) {
        return true;
      }
    }
    return false;
  }
}
