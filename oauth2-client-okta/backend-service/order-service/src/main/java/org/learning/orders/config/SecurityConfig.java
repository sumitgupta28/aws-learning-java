package org.learning.orders.config;

import org.learning.orders.exceptions.ErrorResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.json.JsonMapper;

/** Configures JWT validation and resource-server authorization. */
@Configuration
public class SecurityConfig {

  private final JsonMapper jsonMapper;

  /**
   * Creates security configuration.
   *
   * @param jsonMapper JSON mapper
   */
  public SecurityConfig(final JsonMapper jsonMapper) {
    this.jsonMapper = jsonMapper;
  }

  /**
   * Builds the resource-server security chain.
   *
   * @param http security builder
   * @return configured filter chain
   * @throws Exception when security configuration fails
   */
  @Bean
  SecurityFilterChain securityFilterChain(final HttpSecurity http) throws Exception {
    http.csrf(AbstractHttpConfigurer::disable)
        .authorizeHttpRequests(
            requests ->
                requests
                    .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info")
                    .permitAll()
                    .requestMatchers("/internal/orders", "/internal/orders/**")
                    .authenticated()
                    .anyRequest()
                    .denyAll())
        .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
        .exceptionHandling(
            exceptions ->
                exceptions.authenticationEntryPoint(
                    (request, response, exception) -> {
                      response.setStatus(HttpStatus.UNAUTHORIZED.value());
                      response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                      final ErrorResponse body =
                          ErrorResponse.of(
                              HttpStatus.UNAUTHORIZED,
                              "UNAUTHORIZED",
                              "Authentication required",
                              request.getRequestURI(),
                              request.getHeader("X-Correlation-Id"));
                      jsonMapper.writeValue(response.getOutputStream(), body);
                    }));
    return http.build();
  }
}
