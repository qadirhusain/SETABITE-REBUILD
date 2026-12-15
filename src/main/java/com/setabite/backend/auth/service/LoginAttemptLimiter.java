package com.setabite.backend.auth.service;

import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.common.util.Hashing;
import com.setabite.backend.store.CounterStore;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Ek (IP + email) par galat logins gino. IP chabi mein hai, isliye koi doosre ka account lock nahi kar sakta.
 * Window pehli galat attempt se 15 minute chalta hai. Chabi mein email ka hash jaata hai.
 */
@Component
@RequiredArgsConstructor
public class LoginAttemptLimiter {

    private static final int MAX_FAILURES = 5;
    private static final Duration WINDOW = Duration.ofMinutes(15);

    private final CounterStore counters;

    public void assertAllowed(String ipKey, String email) {
        if (counters.current(key(ipKey, email)) >= MAX_FAILURES) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_LOGIN_ATTEMPTS",
                    "Bahut zyada galat login attempts hue. 15 minute baad try karo, ya Forgot password use karo");
        }
    }

    public void recordFailure(String ipKey, String email) {
        counters.increment(key(ipKey, email), WINDOW);
    }

    public void reset(String ipKey, String email) {
        counters.reset(key(ipKey, email));
    }

    private String key(String ipKey, String email) {
        return "lf:" + Hashing.sha256Hex(ipKey + "|" + email);
    }
}