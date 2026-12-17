package com.sumitdev.login.common.cache;

import java.util.UUID;

/** Minimal credential state needed by authentication flows. */
public record UserSecurityState(UUID userId, String email, String passwordHash, String regionCode) {
}
