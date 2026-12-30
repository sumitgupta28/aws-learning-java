package org.learning.bff.config;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;

/** Adds the optional API audience required by providers such as Auth0. */
@Configuration
public class OAuth2AudienceResolverConfig {

  /**
   * Builds the authorization request resolver.
   *
   * @param registrations client registrations
   * @param audience optional target API audience
   * @return configured resolver
   */
  @Bean
  OAuth2AuthorizationRequestResolver authorizationRequestResolver(
      final ClientRegistrationRepository registrations,
      @Value("${app.oauth-audience:}") final String audience) {
    final DefaultOAuth2AuthorizationRequestResolver resolver =
        new DefaultOAuth2AuthorizationRequestResolver(registrations, "/oauth2/authorization");
    if (!audience.isBlank()) {
      resolver.setAuthorizationRequestCustomizer(
          builder -> builder.additionalParameters(Map.of("audience", audience)));
    }
    return resolver;
  }
}
