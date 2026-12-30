package org.learning.bff.config;

import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.learning.bff.exceptions.ErrorResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

/** Configures browser session security, OIDC, CORS, and CSRF for the BFF. */
@Configuration
@Slf4j
public class SecurityConfig {

  private final JsonMapper jsonMapper;
  private final String frontendUrl;
  private final OAuth2AuthorizationRequestResolver authorizationRequestResolver;

  /**
   * Creates the security configuration.
   *
   * @param jsonMapper JSON mapper
   * @param frontendUrl allowed browser origin and post-login destination
   * @param authorizationRequestResolver provider-specific authorization request resolver
   */
  public SecurityConfig(
      final JsonMapper jsonMapper,
      @Value("${app.frontend-url}") final String frontendUrl,
      final OAuth2AuthorizationRequestResolver authorizationRequestResolver) {
    this.jsonMapper = jsonMapper;
    this.frontendUrl = frontendUrl;
    this.authorizationRequestResolver = authorizationRequestResolver;
  }

  /**
   * Builds the BFF security chain.
   *
   * @param http security builder
   * @return configured filter chain
   * @throws Exception when security setup fails
   */
  @Bean
  SecurityFilterChain securityFilterChain(final HttpSecurity http) throws Exception {
    final CsrfTokenRequestAttributeHandler requestHandler = new CsrfTokenRequestAttributeHandler();
    http.cors(Customizer.withDefaults())
        .csrf(
            csrf ->
                csrf.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                    .csrfTokenRequestHandler(requestHandler))
        .authorizeHttpRequests(
            requests ->
                requests
                    .requestMatchers(
                        "/actuator/health",
                        "/actuator/health/**",
                        "/actuator/info",
                        "/oauth2/**",
                        "/login/**")
                    .permitAll()
                    .requestMatchers("/api/**")
                    .authenticated()
                    .anyRequest()
                    .permitAll())
        .oauth2Login(
            login ->
                login
                    .authorizationEndpoint(
                        endpoint ->
                            endpoint.authorizationRequestResolver(authorizationRequestResolver))
                    .defaultSuccessUrl(frontendUrl, true)
                    .failureHandler(
                        (request, response, exception) -> {
                          final String errorCode =
                              exception instanceof OAuth2AuthenticationException oauth2Exception
                                  ? oauth2Exception.getError().getErrorCode()
                                  : exception.getClass().getSimpleName();
                          final String errorDescription =
                              exception instanceof OAuth2AuthenticationException oauth2Exception
                                  ? oauth2Exception.getError().getDescription()
                                  : "OAuth2 authentication failed";
                          log.warn(
                              "OAuth2 login failed code={} description={} correlationId={}",
                              errorCode,
                              errorDescription,
                              request.getHeader("X-Correlation-Id"));
                          response.sendRedirect(frontendUrl + "?loginError=oauth2");
                        }))
        .exceptionHandling(
            exceptions ->
                exceptions
                    .authenticationEntryPoint(
                        (request, response, exception) -> {
                          response.setStatus(HttpStatus.UNAUTHORIZED.value());
                          response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                          jsonMapper.writeValue(
                              response.getOutputStream(),
                              ErrorResponse.of(
                                  HttpStatus.UNAUTHORIZED,
                                  "AUTHENTICATION_REQUIRED",
                                  "Please sign in",
                                  request.getRequestURI(),
                                  request.getHeader("X-Correlation-Id")));
                        })
                    .accessDeniedHandler(
                        (request, response, exception) -> {
                          response.setStatus(HttpStatus.FORBIDDEN.value());
                          response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                          jsonMapper.writeValue(
                              response.getOutputStream(),
                              ErrorResponse.of(
                                  HttpStatus.FORBIDDEN,
                                  "FORBIDDEN",
                                  "The request was rejected",
                                  request.getRequestURI(),
                                  request.getHeader("X-Correlation-Id")));
                        }));
    return http.build();
  }

  /**
   * Allows the configured frontend to send credentialed browser requests.
   *
   * @return CORS configuration
   */
  @Bean
  CorsConfigurationSource corsConfigurationSource() {
    final CorsConfiguration configuration = new CorsConfiguration();
    configuration.setAllowedOrigins(List.of(frontendUrl));
    configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    configuration.setAllowedHeaders(List.of("Content-Type", "X-XSRF-TOKEN", "X-Correlation-Id"));
    configuration.setExposedHeaders(List.of("X-Correlation-Id"));
    configuration.setAllowCredentials(true);
    final UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", configuration);
    return source;
  }
}
