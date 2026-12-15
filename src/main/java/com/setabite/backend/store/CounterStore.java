package com.setabite.backend.store;

import java.time.Duration;

/** Window wale counters: rate limits, login failures, OTP request limit. */
public interface CounterStore {

    /** Count +1 karta hai. Window pehli baar mein shuru hota hai aur fixed rehta hai. */
    Counter increment(String key, Duration window);

    /** Abhi ka count (increment kiye bina). Key na ho toh 0. */
    long current(String key);

    void reset(String key);

    record Counter(long count, long ttlSeconds) {
    }
}
