package com.setabite.backend.account.service;

import com.setabite.backend.config.AppProperties;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class AccountDeletionJob {

    private final UserRepository users;
    private final AccountDeletionService service;
    private final AppProperties props;

    // har raat 4 baje
    @Scheduled(cron = "${app.account.deletion-cron:0 0 4 * * *}")
    public void run() {
        Instant cutoff = Instant.now().minus(Duration.ofDays(Math.max(0, props.getAccount().getDeletionGraceDays())));
        for (UUID id : users.findIdsDueForDeletion(cutoff, PageRequest.of(0, 500))) {
            try {
                service.deleteIfDue(id);
            } catch (RuntimeException e) {
                log.error("Account delete fail hua (userId={})", id, e);
            }
        }
    }
}