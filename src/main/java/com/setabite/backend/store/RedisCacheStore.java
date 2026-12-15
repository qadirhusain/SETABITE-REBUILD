package com.setabite.backend.store;

import com.setabite.backend.config.AppProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

@Component
@ConditionalOnProperty(name = "app.redis.enabled", havingValue = "true")
public class RedisCacheStore implements CacheStore {

    private final StringRedisTemplate redis;
    private final RedisGuard guard;
    private final String prefix;
    private final InMemoryCacheStore fallback = new InMemoryCacheStore();

    public RedisCacheStore(StringRedisTemplate redis, RedisGuard guard, AppProperties props) {
        this.redis = redis;
        this.guard = guard;
        this.prefix = props.getRedis().getKeyPrefix();
    }

    @Override
    public Optional<String> get(String key) {
        return guard.call(
                () -> Optional.ofNullable(redis.opsForValue().get(prefix + key)),
                () -> fallback.get(key));
    }

    @Override
    public void put(String key, String value, Duration ttl) {
        fallback.put(key, value, ttl);   // local copy: Redis down hone par bhi is server ka logout/status yaad rahe
        guard.run(() -> redis.opsForValue().set(prefix + key, value, ttl), () -> { });
    }

    @Override
    public void delete(String key) {
        fallback.delete(key);
        guard.run(() -> redis.delete(prefix + key), () -> { });
    }
}