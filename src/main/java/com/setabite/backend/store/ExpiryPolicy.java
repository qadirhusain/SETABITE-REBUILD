package com.setabite.backend.store;

import com.github.benmanes.caffeine.cache.Expiry;
import org.jspecify.annotations.NonNull;

/** Har entry ki apni expiry (Caffeine ke liye). */
public class ExpiryPolicy<K, V extends Expiring> implements Expiry<K, V> {

    @Override
    public long expireAfterCreate(@NonNull K key, @NonNull V value, long currentTime) {
        return remaining(value, currentTime);
    }

    @Override
    public long expireAfterUpdate(@NonNull K key, @NonNull V value, long currentTime, long currentDuration) {
        return remaining(value, currentTime);
    }

    @Override
    public long expireAfterRead(@NonNull K key, @NonNull V value, long currentTime, long currentDuration) {
        return currentDuration;
    }

    private long remaining(V value, long now) {
        return Math.max(0L, value.expiresAtNanos() - now);
    }
}
