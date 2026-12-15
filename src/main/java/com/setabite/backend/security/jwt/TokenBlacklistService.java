package com.setabite.backend.security.jwt;

import com.setabite.backend.config.AppProperties;
import com.setabite.backend.store.CacheStore;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class TokenBlacklistService {

    private static final String PREFIX = "bl:";

    private final CacheStore store;
    private final Duration ttl;

    public TokenBlacklistService(CacheStore store, AppProperties props) {
        this.store = store;
        // access token ki max umar + 1 min: uske baad token waise bhi expire ho chuka hota hai
        this.ttl = Duration.ofMinutes(props.getJwt().getAccessExpiryMinutes() + 1);
    }

    public void blacklist(String jti) {
        store.put(PREFIX + jti, "1", ttl);
    }

    public boolean isBlacklisted(String jti) {
        return store.get(PREFIX + jti).isPresent();
    }
}