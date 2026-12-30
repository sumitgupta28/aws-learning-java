package org.learning.bff.user.service;

import java.util.Optional;
import org.learning.bff.user.dto.UserProfile;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

/** Maps an OIDC principal to a token-free browser profile. */
@Service
public class UserService {

  /**
   * Builds the public profile.
   *
   * @param oidcUser authenticated OIDC principal
   * @return browser-safe profile
   */
  public UserProfile profile(final OidcUser oidcUser) {
    final String name =
        Optional.ofNullable(oidcUser.getFullName())
            .filter(value -> !value.isBlank())
            .orElse(oidcUser.getName());
    return new UserProfile(oidcUser.getSubject(), name, oidcUser.getEmail());
  }
}
