package com.setabite.backend.store;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@ConditionalOnProperty(name = "app.redis.enabled", havingValue = "false", matchIfMissing = true)
public class InMemoryCounterStore implements CounterStore {

    private record Window(long count, long expiresAtNanos) implements Expiring {
    }

    private final Cache<String, Window> windows = Caffeine.newBuilder()
            .maximumSize(500_000)
            .expireAfter(new ExpiryPolicy<String, Window>())
            .build();

    @Override
    public Counter increment(String key, Duration window) {
        long windowNanos = window.toNanos();
        Window w = windows.asMap().compute(key, (k, existing) -> {
            long now = System.nanoTime();
            if (existing == null || existing.expiresAtNanos() <= now) {
                return new Window(1, now + windowNanos);
            }
            return new Window(existing.count() + 1, existing.expiresAtNanos());   // window nahi badalta
        });
        return new Counter(w.count(), ttlSeconds(w.expiresAtNanos()));
    }

    @Override
    public long current(String key) {
        Window w = windows.getIfPresent(key);
        return (w == null || w.expiresAtNanos() <= System.nanoTime()) ? 0L : w.count();
    }

    @Override
    public void reset(String key) {
        windows.invalidate(key);
    }

    private long ttlSeconds(long expiresAtNanos) {
        long nanos = Math.max(0L, expiresAtNanos - System.nanoTime());
        return Math.max(1L, (nanos + 999_999_999L) / 1_000_000_000L);
    }
}
