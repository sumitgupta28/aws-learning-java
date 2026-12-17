package com.sumitdev.login.common.cache;

/** Tracks login attempts in a sliding time window. */
public interface LoginAttemptCounter {

    /**
     * Records a login attempt.
     *
     * @param principal normalized login principal
     * @return number of attempts in the active window, or zero when unavailable
     */
    long record(String principal);
}
