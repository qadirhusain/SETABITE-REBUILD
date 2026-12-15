package com.setabite.backend.security;

import com.setabite.backend.store.CacheStore;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserStatusService {

    private static final String PREFIX = "us:";
    private static final Duration TTL = Duration.ofSeconds(30);   // safety net: invalidate chhoot bhi jaye toh 30s mein theek

    private final UserRepository userRepository;
    private final CacheStore store;

    /** User maujood hai aur disabled nahi. Delete ho chuka user bhi false deta hai. */
    public boolean isActive(UUID userId) {
        String key = PREFIX + userId;

        Optional<String> cached = store.get(key);
        if (cached.isPresent()) {
            return "1".equals(cached.get());
        }

        boolean active = userRepository.existsByIdAndDisabledAtIsNull(userId);
        store.put(key, active ? "1" : "0", TTL);
        return active;
    }

    /**
     * Commit ke BAAD delete: pehle karte toh beech mein koi request purani state cache mein dobara bhar deti.
     * Agli request DB se sahi state laakar cache bharegi.
     */
    public void evictAfterCommit(UUID userId) {
        String key = PREFIX + userId;
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    store.delete(key);
                }
            });
        } else {
            store.delete(key);
        }
    }
}