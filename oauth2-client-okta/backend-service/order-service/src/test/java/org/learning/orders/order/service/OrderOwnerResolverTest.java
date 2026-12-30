package org.learning.orders.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.learning.orders.exceptions.InvalidIdentityException;
import org.springframework.security.oauth2.jwt.Jwt;

class OrderOwnerResolverTest {

  private final OrderOwnerResolver resolver = new OrderOwnerResolver();

  @Test
  void resolvesEmailClaimFirstAndNormalizesIt() {
    final Jwt jwt = jwt("Subject", "  Shopper@Example.COM ");

    assertThat(resolver.resolve(jwt)).isEqualTo("shopper@example.com");
  }

  @Test
  void fallsBackToSubjectWhenEmailIsMissing() {
    assertThat(resolver.resolve(jwt("  Okta|123 ", null))).isEqualTo("okta|123");
  }

  @Test
  void rejectsTokenWithoutEmailOrSubject() {
    final Jwt jwt =
        Jwt.withTokenValue("token")
            .header("alg", "RS256")
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(300))
            .build();

    assertThatThrownBy(() -> resolver.resolve(jwt)).isInstanceOf(InvalidIdentityException.class);
  }

  private Jwt jwt(final String subject, final String email) {
    final Jwt.Builder builder =
        Jwt.withTokenValue("token")
            .header("alg", "RS256")
            .subject(subject)
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(300));
    if (email != null) {
      builder.claim("email", email);
    }
    return builder.build();
  }
}
