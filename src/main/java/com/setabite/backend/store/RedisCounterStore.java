package com.setabite.backend.store;

import com.setabite.backend.config.AppProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

@Component
@ConditionalOnProperty(name = "app.redis.enabled", havingValue = "true")
public class RedisCounterStore implements CounterStore {

    // INCR + TTL ek saath (atomic). Agar key par TTL nahi hai (-1) toh bhi laga deta hai: koi key amar nahi
    private static final String INCREMENT_LUA = """
            local count = redis.call('INCR', KEYS[1])
            local ttl = redis.call('PTTL', KEYS[1])
            if count == 1 or ttl < 0 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
              ttl = tonumber(ARGV[1])
            end
            return {count, ttl}
            """;

    @SuppressWarnings("rawtypes")
    private static final DefaultRedisScript<List> INCREMENT_SCRIPT =
            new DefaultRedisScript<>(INCREMENT_LUA, List.class);

    private final StringRedisTemplate redis;
    private final RedisGuard guard;
    private final String prefix;
    private final InMemoryCounterStore fallback = new InMemoryCounterStore();

    public RedisCounterStore(StringRedisTemplate redis, RedisGuard guard, AppProperties props) {
        this.redis = redis;
        this.guard = guard;
        this.prefix = props.getRedis().getKeyPrefix();
    }

    @Override
    public Counter increment(String key, Duration window) {
        return guard.call(() -> redisIncrement(key, window), () -> fallback.increment(key, window));
    }

    @Override
    public long current(String key) {
        return guard.call(() -> {
            String value = redis.opsForValue().get(prefix + key);
            return value == null ? 0L : Long.parseLong(value);
        }, () -> fallback.current(key));
    }

    @Override
    public void reset(String key) {
        fallback.reset(key);
        guard.run(() -> redis.delete(prefix + key), () -> { });
    }

    private Counter redisIncrement(String key, Duration window) {
        List<?> result = redis.execute(INCREMENT_SCRIPT, List.of(prefix + key),
                String.valueOf(window.toMillis()));
        if (result == null || result.size() < 2) {
            throw new RedisSystemException("Redis script ka result galat aaya", null);
        }
        long count = ((Number) result.get(0)).longValue();
        long ttlMillis = ((Number) result.get(1)).longValue();
        return new Counter(count, Math.max(1L, (ttlMillis + 999L) / 1000L));
    }
}