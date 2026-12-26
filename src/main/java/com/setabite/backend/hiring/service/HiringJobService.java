package com.setabite.backend.hiring.service;

import com.setabite.backend.hiring.entity.HireRequest;
import com.setabite.backend.hiring.entity.HireVideo;
import com.setabite.backend.hiring.entity.PlanOrder;
import com.setabite.backend.hiring.enums.HireStatus;
import com.setabite.backend.hiring.enums.OrderStatus;
import com.setabite.backend.hiring.enums.VideoStatus;
import com.setabite.backend.hiring.repository.HireRequestRepository;
import com.setabite.backend.hiring.repository.HireVideoRepository;
import com.setabite.backend.hiring.repository.PlanOrderRepository;
import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.notification.service.AdminNotifier;
import com.setabite.backend.notification.service.NotificationService;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class HiringJobService {

    private static final PageRequest BATCH = PageRequest.of(0, 100);

    private final HireRequestRepository requests;
    private final HireVideoRepository videos;
    private final PlanOrderRepository orders;
    private final ShopProfileRepository shops;
    private final HiringParties partiesLookup;
    private final NotificationService notifications;
    private final AdminNotifier adminNotifier;

    @Transactional(readOnly = true)
    public List<UUID> respondOverdue() {
        return requests.findIdsRespondOverdue(HireStatus.REQUESTED, Instant.now(), BATCH);
    }

    @Transactional(readOnly = true)
    public List<UUID> payOverdue() {
        return requests.findIdsPayOverdue(HireStatus.AWAITING_PAYMENT, Instant.now(), BATCH);
    }

    @Transactional(readOnly = true)
    public List<UUID> travelOverdue() {
        return requests.findIdsTravelPending(HireStatus.AWAITING_PAYMENT,
                Instant.now().minus(HiringRules.TRAVEL_WINDOW), BATCH);
    }

    /** Aadha time nikal gaya aur travel kharcha nahi daala: admin ko yaad dilao. */
    @Transactional
    public void remindAdminsTravel() {
        Instant halfway = Instant.now().minus(HiringRules.TRAVEL_WINDOW.dividedBy(2));
        for (UUID id : requests.findIdsTravelPending(HireStatus.AWAITING_PAYMENT, halfway, BATCH)) {
            adminNotifier.notifyAdmins(NotificationType.TRAVEL_CHARGE_PENDING,
                    "Travel kharcha abhi tak nahi daala. 24 ghante se kam bache hain, warna request cancel hogi.",
                    "/admin/hire-requests/" + id, "TRAVEL_REMIND:" + id, "Travel kharcha baaki hai");
        }
    }

    @Transactional(readOnly = true)
    public List<UUID> reviewOverdue() {
        return videos.findIdsReviewOverdue(VideoStatus.REVIEW, Instant.now(), BATCH);
    }

    @Transactional(readOnly = true)
    public List<UUID> ordersPastExpiry() {
        return orders.findIdsExpiredBefore(OrderStatus.ACTIVE, Instant.now(), BATCH);
    }

    @Transactional
    public void remindInfluencers() {
        Instant now = Instant.now();
        for (HireRequest r : requests.findRespondDueBetween(HireStatus.REQUESTED, now,
                now.plus(Duration.ofHours(24)), BATCH)) {
            var p = partiesLookup.of(r);
            notifications.notify(p.influencerUserId(), NotificationType.HIRE_REMINDER,
                    p.shopName() + " ki hire request par jawab dene ke liye 24 ghante se kam bache hain.",
                    "/influencer/requests/" + r.getId(), "HIRE_REMIND:" + r.getId(), "Request ka jawab do");
        }
    }

    @Transactional
    public void remindClients() {
        Instant now = Instant.now();
        for (HireVideo v : videos.findReviewDueBetween(VideoStatus.REVIEW, now, now.plus(Duration.ofDays(1)), BATCH)) {
            requests.findById(v.getHireRequestId()).ifPresent(r -> {
                if (r.getStatus() != HireStatus.ACCEPTED) {
                    return;
                }
                var p = partiesLookup.of(r);
                notifications.notify(p.shopUserId(), NotificationType.VIDEO_AUTO_APPROVE_SOON,
                        "Ek video kal tak approve nahi hui toh apne aap approve ho jayegi. Abhi dekh lo.",
                        "/shop/hire-requests/" + r.getId(),
                        "VIDEO_SOON:" + v.getId() + ":" + v.getApproveBy().toEpochMilli(),
                        "Video kal auto approve hogi");
            });
        }
    }

    @Transactional
    public void remindOrderExpiry() {
        Instant now = Instant.now();
        for (PlanOrder o : orders.findExpiringBetween(OrderStatus.ACTIVE, now, now.plus(Duration.ofDays(7)), BATCH)) {
            long reserved = requests.sumReserved(o.getId(), HiringRules.DEAD);
            if (reserved >= o.getVideoCount()) {
                continue;
            }
            boolean withinTwo = !o.getExpiresAt().isAfter(now.plus(Duration.ofDays(2)));
            String tag = withinTwo ? "2" : "7";
            shops.findById(o.getShopId()).ifPresent(s -> notifications.notify(s.getUserId(),
                    NotificationType.ORDER_EXPIRING,
                    o.getPlanName() + " plan " + tag + " din mein expire hoga. Bache hue " + (o.getVideoCount() - reserved)
                            + " video abhi use karo, expiry ke baad refund nahi milta.",
                    "/shop/orders/" + o.getId(), "ORDER_EXP" + tag + ":" + o.getId(), "Plan jaldi expire hoga"));
        }
    }
}