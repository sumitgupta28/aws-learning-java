package org.learning.bff.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.learning.bff.exceptions.AuthenticationRequiredException;
import org.learning.bff.exceptions.DownstreamResponseException;
import org.learning.bff.order.dto.CreateOrderRequest;
import org.learning.bff.order.dto.OrderResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AccessToken.TokenType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class OrderRestClientTest {

  @Test
  void refreshesAndRetriesOnceAfterUnauthorized() {
    final RestClient.Builder builder = RestClient.builder().baseUrl("http://order-service:8081");
    final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    final AtomicInteger tokenVersion = new AtomicInteger();
    final AtomicInteger invalidations = new AtomicInteger();
    server
        .expect(requestTo("http://order-service:8081/internal/orders"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("Authorization", "Bearer token-1"))
        .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
    server
        .expect(requestTo("http://order-service:8081/internal/orders"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("Authorization", "Bearer token-2"))
        .andRespond(
            withSuccess(
                """
                {"id":"4f0d6d0e-bc9c-4f39-bc72-6f6a9d66d9b8","item":"Keyboard","quantity":2,"createdAt":"2026-01-01T12:00:00Z"}
                """,
                MediaType.APPLICATION_JSON));
    final OrderRestClient client =
        new OrderRestClient(
            builder.build(),
            () -> token("token-" + (tokenVersion.incrementAndGet())),
            invalidations::incrementAndGet);

    final OrderResponse result = client.create(new CreateOrderRequest("Keyboard", 2));

    assertThat(result.item()).isEqualTo("Keyboard");
    assertThat(invalidations).hasValue(1);
    server.verify();
  }

  @Test
  void failsAsAuthenticationRequiredAfterSecondUnauthorized() {
    final RestClient.Builder builder = RestClient.builder().baseUrl("http://order-service:8081");
    final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    server
        .expect(requestTo("http://order-service:8081/internal/orders"))
        .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
    server
        .expect(requestTo("http://order-service:8081/internal/orders"))
        .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
    final OrderRestClient client =
        new OrderRestClient(builder.build(), () -> token("token"), () -> {});

    assertThatThrownBy(() -> client.list()).isInstanceOf(AuthenticationRequiredException.class);
    server.verify();
  }

  @Test
  void doesNotRetryNonUnauthorizedResponse() {
    final RestClient.Builder builder = RestClient.builder().baseUrl("http://order-service:8081");
    final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    final AtomicInteger invalidations = new AtomicInteger();
    server
        .expect(requestTo("http://order-service:8081/internal/orders"))
        .andRespond(withStatus(HttpStatus.BAD_REQUEST));
    final OrderRestClient client =
        new OrderRestClient(builder.build(), () -> token("token"), invalidations::incrementAndGet);

    assertThatThrownBy(() -> client.list()).isInstanceOf(DownstreamResponseException.class);
    assertThat(invalidations).hasValue(0);
    server.verify();
  }

  private OAuth2AccessToken token(final String value) {
    return new OAuth2AccessToken(
        TokenType.BEARER, value, Instant.now(), Instant.now().plusSeconds(300));
  }
}
