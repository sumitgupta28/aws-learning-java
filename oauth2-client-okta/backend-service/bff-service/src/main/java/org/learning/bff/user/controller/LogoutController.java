package org.learning.bff.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.Optional;
import org.learning.bff.user.dto.LogoutResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Invalidates the BFF session without exposing Okta tokens. */
@RestController
@RequestMapping("/api")
public class LogoutController {

  private final String frontendUrl;
  private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();

  /**
   * Creates the controller.
   *
   * @param frontendUrl post-logout browser destination
   */
  public LogoutController(@Value("${app.frontend-url}") final String frontendUrl) {
    this.frontendUrl = frontendUrl;
  }

  /**
   * Clears local security and server-session state.
   *
   * @param request current request
   * @param response current response
   * @param authentication current authentication
   * @return post-logout browser destination
   */
  @PostMapping("/logout")
  @Operation(summary = "Log out of the BFF")
  @ApiResponse(responseCode = "200", description = "Session invalidated")
  public LogoutResponse logout(
      final HttpServletRequest request,
      final HttpServletResponse response,
      final Authentication authentication) {
    logoutHandler.logout(request, response, authentication);
    Optional.ofNullable(request.getSession(false)).ifPresent(HttpSession::invalidate);
    return new LogoutResponse(frontendUrl);
  }
}
