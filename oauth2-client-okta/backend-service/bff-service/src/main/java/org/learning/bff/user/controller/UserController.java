package org.learning.bff.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.learning.bff.user.dto.UserProfile;
import org.learning.bff.user.service.UserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes the authenticated profile without returning OAuth2 tokens. */
@RestController
@RequestMapping("/api")
@Tag(name = "Current user")
public class UserController {

  private final UserService userService;

  /**
   * Creates the controller.
   *
   * @param userService profile mapper
   */
  public UserController(final UserService userService) {
    this.userService = userService;
  }

  /**
   * Returns the current authenticated user.
   *
   * @param oidcUser server-side OIDC principal
   * @return browser-safe profile
   */
  @GetMapping("/user")
  @Operation(summary = "Read the authenticated user")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Profile returned"),
    @ApiResponse(responseCode = "401", description = "Authentication required")
  })
  public UserProfile currentUser(
      @AuthenticationPrincipal final OidcUser oidcUser, final CsrfToken csrfToken) {
    csrfToken.getToken();
    return userService.profile(oidcUser);
  }
}
