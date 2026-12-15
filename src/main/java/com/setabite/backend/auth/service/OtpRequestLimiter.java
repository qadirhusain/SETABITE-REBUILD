package com.setabite.backend.auth.service;

import com.setabite.backend.store.CounterStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class OtpRequestLimiter {

    private static final int MAX_PER_HOUR = 5;
    private static final Duration WINDOW = Duration.ofHours(1);

    private final CounterStore counters;

    /** true = request allowed. Window pehli request se 1 ghanta chalta hai. */
    public boolean tryAcquire(UUID userId) {
        return counters.increment("otpreq:" + userId, WINDOW).count() <= MAX_PER_HOUR;
    }
}