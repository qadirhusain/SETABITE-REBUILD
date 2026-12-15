package com.setabite.backend.store;

import java.time.Duration;
import java.util.Optional;

/** Chhoti strings TTL ke saath: token blacklist, user status cache. */
public interface CacheStore {

    Optional<String> get(String key);

    void put(String key, String value, Duration ttl);

    void delete(String key);
}
