package com.setabite.backend.store;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Redis call ko surakshit chalata hai: fail hui toh fallback. 3 fail ke baad 10 second Redis ko bypass,
 * phir ek call se test, theek hua toh wapas Redis par.
 */
@Slf4j
@Component
public class RedisGuard {

    private static final int FAILURES_TO_OPEN = 3;
    private static final long OPEN_NANOS = Duration.ofSeconds(10).toNanos();

    private final AtomicInteger failures = new AtomicInteger();
    private volatile long openUntilNanos = 0L;   // 0 = circuit band (Redis chal raha hai)

    public <T> T call(Supplier<T> redisCall, Supplier<T> fallback) {
        if (isOpen()) {
            return fallback.get();
        }
        try {
            T result = redisCall.get();
            onSuccess();
            return result;
        } catch (DataAccessException e) {
            onFailure(e);
            return fallback.get();
        }
    }

    public void run(Runnable redisCall, Runnable fallback) {
        call(() -> {
            redisCall.run();
            return null;
        }, () -> {
            fallback.run();
            return null;
        });
    }

    private boolean isOpen() {
        long until = openUntilNanos;
        if (until == 0L) {
            return false;
        }
        if (System.nanoTime() - until < 0) {
            return true;
        }
        // bypass ka time khatam: ek call se test, ek aur fail hua toh phir band
        openUntilNanos = 0L;
        failures.set(FAILURES_TO_OPEN - 1);
        return false;
    }

    private void onSuccess() {
        if (failures.getAndSet(0) >= FAILURES_TO_OPEN - 1) {
            log.info("Redis wapas theek ho gaya");
        }
    }

    private void onFailure(DataAccessException e) {
        int count = failures.incrementAndGet();
        if (count >= FAILURES_TO_OPEN) {
            openUntilNanos = System.nanoTime() + OPEN_NANOS;
            log.warn("Redis fail ho raha hai ({}), 10 second ke liye in-memory fallback", e.getMessage());
        } else {
            log.debug("Redis call fail hui ({}/{})", count, FAILURES_TO_OPEN, e);
        }
    }
}