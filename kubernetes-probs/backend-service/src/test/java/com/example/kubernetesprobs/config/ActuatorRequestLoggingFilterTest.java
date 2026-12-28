package com.example.kubernetesprobs.config;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class ActuatorRequestLoggingFilterTest {

    private final ActuatorRequestLoggingFilter filter = new ActuatorRequestLoggingFilter();
    private final Logger logger = (Logger) LoggerFactory.getLogger(ActuatorRequestLoggingFilter.class);
    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() {
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
        appender.stop();
    }

    @Test
    void logsSuccessfulActuatorRequestAtInfo() throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/health");
        final MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(200);

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(appender.list)
                .singleElement()
                .satisfies(event -> {
                    assertThat(event.getLevel()).isEqualTo(Level.INFO);
                    assertThat(event.getFormattedMessage())
                            .contains("ACTUATOR_REQUEST")
                            .contains("method=GET")
                            .contains("uri=/actuator/health")
                            .contains("status=200")
                            .contains("durationMs=");
                });
    }

    @Test
    void logsFailedActuatorRequestAtWarn() throws Exception {
        final MockHttpServletRequest request =
                new MockHttpServletRequest("GET", "/actuator/health/readiness");
        final MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(503);

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(appender.list)
                .singleElement()
                .satisfies(event -> {
                    assertThat(event.getLevel()).isEqualTo(Level.WARN);
                    assertThat(event.getFormattedMessage())
                            .contains("uri=/actuator/health/readiness")
                            .contains("status=503");
                });
    }

    @Test
    void ignoresApplicationTraffic() throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/hello");
        final MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(appender.list).isEmpty();
    }
}
