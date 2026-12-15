package com.setabite.backend.auth.service;

import com.setabite.backend.auth.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
@Component
public class ExpiredRefreshTokenCleanupJob {

    // expire hone ke baad 1 din aur rakhte hain (clock skew / debugging ke liye)
    private static final Duration RETENTION = Duration.ofDays(1);
    private static final int BATCH_SIZE = 5_000;
    private static final int MAX_BATCHES_PER_RUN = 100;

    private final RefreshTokenRepository repository;

    // default: roz raat 3:30 (second minute hour day month weekday)
    @Scheduled(cron = "${app.cleanup.refresh-tokens-cron:0 30 3 * * *}")
    public void cleanup() {
        // sirf EXPIRED rows: revoked par unexpired rows reuse-detection ke liye rehti hain
        Instant cutoff = Instant.now().minus(RETENTION);
        int total = 0;

        try {
            for (int i = 0; i < MAX_BATCHES_PER_RUN; i++) {
                List<UUID> ids = repository.findExpiredIds(cutoff, PageRequest.of(0, BATCH_SIZE));
                if (ids.isEmpty()) {
                    break;
                }
                repository.deleteAllByIdInBatch(ids);   // har batch ka apna chhota transaction
                total += ids.size();
                if (ids.size() < BATCH_SIZE) {
                    break;
                }
            }
        } catch (RuntimeException e) {
            log.error("Expired refresh tokens ka cleanup fail hua", e);
        }

        if (total > 0) {
            log.info("{} expired refresh tokens delete kiye", total);
        }
    }
}
