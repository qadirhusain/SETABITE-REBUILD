package com.setabite.backend.payment.service;

import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.hiring.enums.OrderStatus;
import com.setabite.backend.hiring.repository.PlanOrderRepository;
import com.setabite.backend.payment.enums.RefundStatus;
import com.setabite.backend.payment.repository.PaymentRepository;
import com.setabite.backend.payment.repository.RefundRepository;
import com.setabite.backend.payment.repository.WebhookEventRepository;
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
public class PaymentJobs {

    private final PaymentRepository payments;
    private final RefundRepository refunds;
    private final PlanOrderRepository orders;
    private final WebhookEventRepository webhookEvents;
    private final PaymentSyncService sync;
    private final RefundService refundService;
    private final OrderCloseService orderClose;
    private final WebhookService webhooks;

    // 7 din, har round 50; paid orders bhi (dusra payment pakadne ke liye)
    @Scheduled(cron = "${app.payment.cron.reconcile:0 8/10 * * * *}")
    public void reconcile() {
        for (UUID id : payments.findIdsToCheck(Instant.now().minus(Duration.ofDays(7)), PageRequest.of(0, 50))) {
            try {
                payments.touch(id, Instant.now());
                payments.findById(id).ifPresent(p -> sync.syncOrder(p.getRazorpayOrderId()));
            } catch (ApiException e) {
                if ("PAYMENT_GATEWAY_ERROR".equals(e.getCode())) {
                    return;                                  // Razorpay down: agle round mein
                }
                log.error("Reconcile fail {}", id, e);
            } catch (RuntimeException e) {
                log.error("Reconcile fail {}", id, e);
            }
        }
    }

    @Scheduled(cron = "${app.payment.cron.refunds:30 */2 * * * *}")
    public void sendRefunds() {
        for (UUID id : refunds.findIdsByStatus(RefundStatus.PENDING)) {
            try {
                refundService.process(id);
            } catch (RuntimeException e) {
                log.error("Refund fail {}", id, e);
            }
        }
    }

    @Scheduled(cron = "${app.payment.cron.expire:0 40 * * * *}")
    public void expireUnpaidOrders() {
        Instant before = Instant.now().minus(Duration.ofHours(24));
        for (UUID id : orders.findStale(OrderStatus.PENDING_PAYMENT, before, PageRequest.of(0, 50))) {
            try {
                sync.syncPlanOrder(id);                      // pehle confirm: paisa aaya toh nahi
                orderClose.expireUnpaid(id, before);
            } catch (RuntimeException e) {
                log.error("Order expire fail {}", id, e);
            }
        }
    }

    @Scheduled(cron = "${app.payment.cron.webhooks:0 3/10 * * * *}")
    public void retryWebhooks() {
        for (UUID id : webhookEvents.findRetryable(Instant.now().minus(Duration.ofMinutes(1)))) {
            try {
                webhooks.retry(id);
            } catch (RuntimeException e) {
                log.warn("Webhook retry fail {}: {}", id, e.getMessage());
            }
        }
    }
}