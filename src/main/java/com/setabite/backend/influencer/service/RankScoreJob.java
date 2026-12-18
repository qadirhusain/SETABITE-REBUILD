package com.setabite.backend.influencer.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class RankScoreJob {

    private final RankScoreService rankScoreService;

    // har ghante 10 minute par (second minute hour day month weekday)
    @Scheduled(cron = "${app.rank.cron:0 10 * * * *}")
    public void run() {
        try {
            int page = 0;
            while (rankScoreService.recomputePage(page)) {
                page++;
            }
        } catch (RuntimeException e) {
            log.error("Rank score recompute fail hua", e);
        }
    }
}