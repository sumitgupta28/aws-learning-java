package org.learning.bff.user.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.learning.bff.user.dto.UserProfile;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;

class UserServiceTest {

  @Test
  void exposesOnlyBrowserSafeProfileFields() {
    final OidcIdToken idToken =
        OidcIdToken.withTokenValue("not-returned")
            .subject("00u123")
            .claim("name", "Asha Example")
            .claim("email", "asha@example.com")
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(300))
            .build();
    final OidcUser oidcUser =
        new DefaultOidcUser(java.util.List.of(new OidcUserAuthority(idToken)), idToken, "sub");

    final UserProfile profile = new UserService().profile(oidcUser);

    assertThat(profile)
        .extracting(UserProfile::subject, UserProfile::name, UserProfile::email)
        .containsExactly("00u123", "Asha Example", "asha@example.com");
  }
}
