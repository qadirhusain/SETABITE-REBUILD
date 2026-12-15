package com.setabite.backend.store;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

@Component
@ConditionalOnProperty(name = "app.redis.enabled", havingValue = "false", matchIfMissing = true)
public class InMemoryCacheStore implements CacheStore {

    private record Entry(String value, long expiresAtNanos) implements Expiring {
    }

    private final Cache<String, Entry> cache = Caffeine.newBuilder()
            .maximumSize(500_000)
            .expireAfter(new ExpiryPolicy<String, Entry>())
            .build();

    @Override
    public Optional<String> get(String key) {
        Entry e = cache.getIfPresent(key);
        if (e == null || e.expiresAtNanos() <= System.nanoTime()) {
            return Optional.empty();
        }
        return Optional.of(e.value());
    }

    @Override
    public void put(String key, String value, Duration ttl) {
        cache.put(key, new Entry(value, System.nanoTime() + ttl.toNanos()));
    }

    @Override
    public void delete(String key) {
        cache.invalidate(key);
    }
}