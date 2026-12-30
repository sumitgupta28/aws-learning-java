package org.learning.orders.order.service;

import java.util.Optional;
import org.learning.orders.exceptions.InvalidIdentityException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

/** Resolves stable order ownership from trusted Okta JWT claims. */
@Service
public class OrderOwnerResolver {

  /**
   * Uses email when present and otherwise the subject claim.
   *
   * @param jwt validated JWT
   * @return normalized owner identity
   */
  public String resolve(final Jwt jwt) {
    final String email = jwt.getClaimAsString("email");
    return Optional.ofNullable(email)
        .map(String::trim)
        .filter(value -> !value.isBlank())
        .or(() -> Optional.ofNullable(jwt.getSubject()).map(String::trim))
        .filter(value -> !value.isBlank())
        .map(String::toLowerCase)
        .orElseThrow(InvalidIdentityException::new);
  }
}
