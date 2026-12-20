package com.setabite.backend.shop.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ShopRankScoreJob {

    private final ShopRankScoreService rankScoreService;

    @Scheduled(cron = "${app.shop-rank.cron:0 25 * * * *}")
    public void run() {
        try {
            int page = 0;
            while (rankScoreService.recomputePage(page)) {
                page++;
            }
        } catch (RuntimeException e) {
            log.error("Shop rank score recompute fail hua", e);
        }
    }
}