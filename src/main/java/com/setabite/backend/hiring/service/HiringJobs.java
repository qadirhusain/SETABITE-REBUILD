package com.setabite.backend.hiring.service;

import com.setabite.backend.payment.service.PaymentSyncService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

@Slf4j
@Component
@RequiredArgsConstructor
public class HiringJobs {

    private final HiringJobService jobs;
    private final HireRequestService hireRequests;
    private final HireVideoService hireVideos;
    private final OrderLifecycleService lifecycle;
    private final PaymentSyncService paymentSync;

    // har 10 minute: 48h jawab, 24h extra payment, 3 din auto approve
    @Scheduled(cron = "${app.hiring.cron.frequent:0 */10 * * * *}")
    public void frequent() {
        each("jawab time out", jobs.respondOverdue(), hireRequests::timeoutIfDue);
        each("extra payment time out", jobs.payOverdue(), id -> {
            paymentSync.syncHire(id);              // Razorpay se confirm, tabhi cancel
            hireRequests.cancelUnpaidIfDue(id);
        });
        each("travel charge time out", jobs.travelOverdue(), hireRequests::cancelTravelPendingIfDue);
        each("video auto approve", jobs.reviewOverdue(), hireVideos::autoApprove);
    }

    // har ghante 20 minute par: plan expiry aur reminders
    @Scheduled(cron = "${app.hiring.cron.hourly:0 20 * * * *}")
    public void hourly() {
        each("order expiry", jobs.ordersPastExpiry(), lifecycle::expireIfDue);
        safely("influencer reminder", jobs::remindInfluencers);
        safely("travel charge reminder", jobs::remindAdminsTravel);
        safely("client reminder", jobs::remindClients);
        safely("order expiry reminder", jobs::remindOrderExpiry);
    }

    private void each(String name, List<UUID> ids, Consumer<UUID> action) {
        for (UUID id : ids) {
            try {
                action.accept(id);
            } catch (RuntimeException e) {
                log.error("Hiring job '{}' fail hua (id={})", name, id, e);
            }
        }
    }

    private void safely(String name, Runnable task) {
        try {
            task.run();
        } catch (RuntimeException e) {
            log.error("Hiring job '{}' fail hua", name, e);
        }
    }
}