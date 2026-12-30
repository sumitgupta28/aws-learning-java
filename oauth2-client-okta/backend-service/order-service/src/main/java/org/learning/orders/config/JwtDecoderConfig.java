package org.learning.orders.config;

import java.util.Collection;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** Validates issuer and an optional API audience on access tokens. */
@Configuration
public class JwtDecoderConfig {

  /**
   * Creates a decoder with the optional audience check.
   *
   * @param issuer expected token issuer
   * @param audience optional expected API audience
   * @return configured JWT decoder
   */
  @Bean
  JwtDecoder jwtDecoder(
      @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") final String issuer,
      @Value("${app.oauth-audience:}") final String audience) {
    final NimbusJwtDecoder decoder = (NimbusJwtDecoder) JwtDecoders.fromIssuerLocation(issuer);
    OAuth2TokenValidator<Jwt> issuerValidator = JwtValidators.createDefaultWithIssuer(issuer);
    if (!audience.isBlank()) {
      final JwtClaimValidator<Object> audienceValidator =
          new JwtClaimValidator<>("aud", value -> containsAudience(value, audience));
      issuerValidator = new DelegatingOAuth2TokenValidator<>(issuerValidator, audienceValidator);
    }
    decoder.setJwtValidator(issuerValidator);
    return decoder;
  }

  private boolean containsAudience(final Object claim, final String expected) {
    if (claim instanceof String singleAudience) {
      return expected.equals(singleAudience);
    }
    return claim instanceof Collection<?> audiences && audiences.contains(expected);
  }
}
