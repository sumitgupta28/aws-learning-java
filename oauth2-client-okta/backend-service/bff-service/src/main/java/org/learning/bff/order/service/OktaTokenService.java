package org.learning.bff.order.service;

import java.time.Instant;
import java.util.Objects;
import org.learning.bff.exceptions.AuthenticationRequiredException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Owns access-token authorization and server-side forced-refresh preparation. */
@Service
public class OktaTokenService {

  private static final String REGISTRATION_ID = "okta";

  private final OAuth2AuthorizedClientManager clientManager;
  private final OAuth2AuthorizedClientRepository clientRepository;

  /**
   * Creates the token service.
   *
   * @param clientManager refresh-capable manager
   * @param clientRepository server-side authorized-client store
   */
  public OktaTokenService(
      final OAuth2AuthorizedClientManager clientManager,
      final OAuth2AuthorizedClientRepository clientRepository) {
    this.clientManager = clientManager;
    this.clientRepository = clientRepository;
  }

  /**
   * Returns an access token valid under the configured clock-skew policy.
   *
   * @return usable access token
   */
  public OAuth2AccessToken currentAccessToken() {
    return authorize().getAccessToken();
  }

  /** Marks the current access token as expired while retaining the refresh token. */
  public void invalidateAccessToken() {
    final ServletRequestAttributes attributes = currentAttributes();
    final OAuth2AuthorizedClient current = authorize();
    if (current.getRefreshToken() == null) {
      throw new AuthenticationRequiredException("No Okta refresh token is available");
    }
    final OAuth2AccessToken accessToken = current.getAccessToken();
    final OAuth2AccessToken expired =
        new OAuth2AccessToken(
            accessToken.getTokenType(),
            accessToken.getTokenValue(),
            Instant.now().minusSeconds(120),
            Instant.now().minusSeconds(60),
            accessToken.getScopes());
    final OAuth2AuthorizedClient expiredClient =
        new OAuth2AuthorizedClient(
            current.getClientRegistration(),
            current.getPrincipalName(),
            expired,
            current.getRefreshToken());
    clientRepository.saveAuthorizedClient(
        expiredClient, authentication(), attributes.getRequest(), attributes.getResponse());
  }

  private OAuth2AuthorizedClient authorize() {
    final OAuth2AuthorizeRequest request =
        OAuth2AuthorizeRequest.withClientRegistrationId(REGISTRATION_ID)
            .principal(authentication())
            .build();
    final OAuth2AuthorizedClient authorizedClient = clientManager.authorize(request);
    if (authorizedClient == null) {
      throw new AuthenticationRequiredException("Okta authorized client is unavailable");
    }
    return authorizedClient;
  }

  private Authentication authentication() {
    final Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null || !authentication.isAuthenticated()) {
      throw new AuthenticationRequiredException("Authentication required");
    }
    return authentication;
  }

  private ServletRequestAttributes currentAttributes() {
    return (ServletRequestAttributes)
        Objects.requireNonNull(
            RequestContextHolder.getRequestAttributes(), "No servlet request is active");
  }
}
