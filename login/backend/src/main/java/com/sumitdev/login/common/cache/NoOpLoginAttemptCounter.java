package com.sumitdev.login.common.cache;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Login-attempt counter implementation that always reports no retained attempts. */
@Component
@ConditionalOnProperty(name = "app.cache.mode", havingValue = "noop")
public class NoOpLoginAttemptCounter implements LoginAttemptCounter {

    @Override
    public long record(String principal) {
        return 0;
    }
}
