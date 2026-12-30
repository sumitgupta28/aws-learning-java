package org.learning.bff.config;

import java.time.Duration;
import org.learning.bff.order.service.OktaTokenService;
import org.learning.bff.order.service.OrderRestClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProvider;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.web.client.RestClient;

/** Configures refresh-capable Okta clients and the internal order REST client. */
@Configuration
public class OAuth2ClientConfig {

  /**
   * Builds an Okta client manager with proactive 60-second token skew.
   *
   * @param registrations configured client registrations
   * @param authorizedClients server-side authorized-client store
   * @return configured manager
   */
  @Bean
  OAuth2AuthorizedClientManager authorizedClientManager(
      final ClientRegistrationRepository registrations,
      final OAuth2AuthorizedClientRepository authorizedClients) {
    final OAuth2AuthorizedClientProvider provider =
        OAuth2AuthorizedClientProviderBuilder.builder()
            .authorizationCode()
            .refreshToken(configurer -> configurer.clockSkew(Duration.ofSeconds(60)))
            .build();
    final DefaultOAuth2AuthorizedClientManager manager =
        new DefaultOAuth2AuthorizedClientManager(registrations, authorizedClients);
    manager.setAuthorizedClientProvider(provider);
    return manager;
  }

  /**
   * Builds the order-service RestClient with bounded I/O timeouts.
   *
   * @param orderServiceUrl configured internal base URL
   * @return configured client
   */
  @Bean
  RestClient orderServiceRestClient(
      @Value("${app.order-service-url}") final String orderServiceUrl) {
    final SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout(Duration.ofSeconds(2));
    requestFactory.setReadTimeout(Duration.ofSeconds(5));
    return RestClient.builder()
        .baseUrl(orderServiceUrl)
        .requestFactory(requestFactory)
        .defaultHeader("Accept", "application/json")
        .build();
  }

  /**
   * Wires the token-aware downstream client without accepting tokens from browser code.
   *
   * @param restClient configured RestClient
   * @param orderProxyService token/session service
   * @return order REST client
   */
  @Bean
  OrderRestClient orderRestClient(
      final RestClient restClient, final OktaTokenService tokenService) {
    return new OrderRestClient(
        restClient, tokenService::currentAccessToken, tokenService::invalidateAccessToken);
  }
}
