package com.setabite.backend.user.service;

import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class UnverifiedUserCleanupJob {

    private static final Duration MAX_AGE = Duration.ofHours(48);

    private final UserRepository userRepository;

    // default: har ghante (second minute hour day month weekday)
    @Scheduled(cron = "${app.cleanup.unverified-cron:0 0 * * * *}")
    @Transactional
    public void cleanup() {
        int deleted = userRepository.deleteUnverifiedUpdatedBefore(Instant.now().minus(MAX_AGE));
        if (deleted > 0) {
            log.info("{} purane unverified user delete kiye", deleted);
        }
    }
}