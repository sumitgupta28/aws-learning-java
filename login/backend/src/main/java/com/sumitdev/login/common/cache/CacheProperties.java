package com.sumitdev.login.common.cache;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Configuration for authentication caches and login-attempt tracking. */
@ConfigurationProperties(prefix = "app.cache")
public record CacheProperties(Mode mode, Redis redis) {

    /** Supported cache backends. */
    public enum Mode {
        REDIS,
        MEMORY,
        NOOP
    }

    /**
     * Supplies safe defaults when optional cache settings are omitted.
     */
    public CacheProperties {
        mode = mode == null ? Mode.MEMORY : mode;
        redis = redis == null ? new Redis(null, null, null, null, null, null, null, null, null) : redis;
    }

    /** Redis connectivity and expiration settings. */
    public record Redis(
            String host,
            Integer port,
            Integer database,
            String username,
            String password,
            Duration commandTimeout,
            Duration userSecurityStateTtl,
            Duration jwksTtl,
            Duration loginAttemptWindow
    ) {
        /**
         * Supplies development-safe defaults for individual Redis settings.
         */
        public Redis {
            host = host == null ? "localhost" : host;
            port = port == null ? 6379 : port;
            database = database == null ? 0 : database;
            commandTimeout = commandTimeout == null ? Duration.ofSeconds(2) : commandTimeout;
            userSecurityStateTtl = userSecurityStateTtl == null ? Duration.ofMinutes(5) : userSecurityStateTtl;
            jwksTtl = jwksTtl == null ? Duration.ofHours(1) : jwksTtl;
            loginAttemptWindow = loginAttemptWindow == null ? Duration.ofMinutes(15) : loginAttemptWindow;
        }
    }
}
