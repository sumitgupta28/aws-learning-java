package org.learning.bff.order.service;

import java.util.List;
import org.learning.bff.exceptions.AuthenticationRequiredException;
import org.learning.bff.exceptions.DownstreamResponseException;
import org.learning.bff.exceptions.DownstreamServiceException;
import org.learning.bff.order.dto.CreateOrderRequest;
import org.learning.bff.order.dto.OrderResponse;
import org.slf4j.MDC;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/** Calls the internal order service using a server-held Okta access token. */
public class OrderRestClient {

  private final RestClient restClient;
  private final AccessTokenSupplier accessTokenSupplier;
  private final TokenInvalidator tokenInvalidator;

  /**
   * Creates the downstream client.
   *
   * @param restClient configured order-service client
   * @param accessTokenSupplier token authorization operation
   * @param tokenInvalidator forced-refresh preparation operation
   */
  public OrderRestClient(
      final RestClient restClient,
      final AccessTokenSupplier accessTokenSupplier,
      final TokenInvalidator tokenInvalidator) {
    this.restClient = restClient;
    this.accessTokenSupplier = accessTokenSupplier;
    this.tokenInvalidator = tokenInvalidator;
  }

  /**
   * Creates an order, refreshing and retrying once on a definitive 401.
   *
   * @param request order input
   * @return created order
   */
  public OrderResponse create(final CreateOrderRequest request) {
    return execute(() -> createOnce(request, accessTokenSupplier.get()));
  }

  /**
   * Lists orders, refreshing and retrying once on a definitive 401.
   *
   * @return owner-scoped orders
   */
  public List<OrderResponse> list() {
    return execute(() -> listOnce(accessTokenSupplier.get()));
  }

  private <T> T execute(final Request<T> request) {
    try {
      return request.perform();
    } catch (final RestClientResponseException exception) {
      if (exception.getStatusCode() != HttpStatus.UNAUTHORIZED) {
        throw mapResponse(exception);
      }
      tokenInvalidator.invalidate();
      try {
        return request.perform();
      } catch (final RestClientResponseException retryException) {
        if (retryException.getStatusCode() == HttpStatus.UNAUTHORIZED) {
          throw new AuthenticationRequiredException(
              "The downstream session requires re-authentication", retryException);
        }
        throw mapResponse(retryException);
      }
    } catch (final OAuth2AuthorizationException | OAuth2AuthenticationException exception) {
      throw new AuthenticationRequiredException(
          "The Okta authorization could not be refreshed", exception);
    } catch (final ResourceAccessException exception) {
      throw new DownstreamServiceException(
          "The order service is temporarily unavailable", exception);
    }
  }

  private OrderResponse createOnce(
      final CreateOrderRequest request, final OAuth2AccessToken accessToken) {
    final RestClient.RequestBodySpec specification =
        restClient
            .post()
            .uri("/internal/orders")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken.getTokenValue())
            .body(request);
    addCorrelation(specification);
    return specification.retrieve().body(OrderResponse.class);
  }

  private List<OrderResponse> listOnce(final OAuth2AccessToken accessToken) {
    final RestClient.RequestHeadersSpec<?> specification =
        restClient
            .get()
            .uri("/internal/orders")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken.getTokenValue());
    addCorrelation(specification);
    return specification.retrieve().body(new ParameterizedTypeReference<>() {});
  }

  private void addCorrelation(final RestClient.RequestHeadersSpec<?> specification) {
    final String correlationId = MDC.get("correlationId");
    if (correlationId != null && !correlationId.isBlank()) {
      specification.header("X-Correlation-Id", correlationId);
    }
  }

  private DownstreamResponseException mapResponse(final RestClientResponseException exception) {
    if (exception.getStatusCode().is4xxClientError()) {
      return new DownstreamResponseException(
          exception.getStatusCode(), "DOWNSTREAM_CLIENT_ERROR", "The order request was rejected");
    }
    return new DownstreamResponseException(
        HttpStatus.SERVICE_UNAVAILABLE,
        "DOWNSTREAM_UNAVAILABLE",
        "The order service is temporarily unavailable");
  }

  /** Supplies an authorized access token for the current request. */
  @FunctionalInterface
  public interface AccessTokenSupplier {
    /**
     * Returns a usable token.
     *
     * @return access token
     */
    OAuth2AccessToken get();
  }

  /** Marks the currently authorized access token for refresh. */
  @FunctionalInterface
  public interface TokenInvalidator {
    /** Invalidates only the access-token expiry state while preserving refresh token state. */
    void invalidate();
  }

  @FunctionalInterface
  private interface Request<T> {
    T perform();
  }
}
