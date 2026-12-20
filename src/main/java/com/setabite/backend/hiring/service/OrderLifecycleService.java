package com.setabite.backend.hiring.service;

import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.hiring.entity.OrderServiceItem;
import com.setabite.backend.hiring.entity.PlanOrder;
import com.setabite.backend.hiring.enums.HireStatus;
import com.setabite.backend.hiring.enums.OrderStatus;
import com.setabite.backend.hiring.enums.ServiceType;
import com.setabite.backend.hiring.enums.WorkStatus;
import com.setabite.backend.hiring.repository.HireRequestRepository;
import com.setabite.backend.hiring.repository.HireVideoRepository;
import com.setabite.backend.hiring.repository.OrderServiceItemRepository;
import com.setabite.backend.hiring.repository.PlanOrderRepository;
import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.notification.service.NotificationService;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrderLifecycleService {

    private final PlanOrderRepository orders;
    private final HireRequestRepository requests;
    private final HireVideoRepository videos;
    private final OrderServiceItemRepository services;
    private final ShopProfileRepository shops;
    private final NotificationService notifications;

    public PlanOrder lock(UUID orderId) {
        return orders.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order nahi mila"));
    }

    /**
     * V13 (Razorpay): payment server par verify hone ke baad hi call hoga. Do baar call safe.
     * CANCELLED jaise status par exception: V13 us payment ko refund kare.
     */
    @Transactional
    public PlanOrder activate(UUID orderId) {
        PlanOrder o = lock(orderId);
        if (o.getStatus() == OrderStatus.ACTIVE) {
            return o;
        }
        if (o.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_PAYABLE",
                    "Is order ka payment ab nahi liya ja sakta (status " + o.getStatus() + ")");
        }
        Instant now = Instant.now();
        o.setStartsAt(now);
        o.setExpiresAt(now.plus(Duration.ofDays(o.getValidityDays())));
        o.setStatus(OrderStatus.ACTIVE);

        if (o.isWebsiteIncluded() && services.findByOrderId(o.getId()).isEmpty()) {
            OrderServiceItem site = new OrderServiceItem();
            site.setOrderId(o.getId());
            site.setType(ServiceType.WEBSITE);
            site.setStatus(WorkStatus.PENDING);
            site.setDueAt(now.plus(Duration.ofDays(HiringRules.WEBSITE_DAYS)));
            services.save(site);
        }
        shops.findById(o.getShopId()).ifPresent(shop -> notifications.notify(shop.getUserId(),
                NotificationType.ORDER_ACTIVATED,
                o.getPlanName() + " plan active ho gaya. Ab influencers chuno aur videos baanto.",
                "/shop/orders/" + o.getId(), "ORDER_ACTIVATED:" + o.getId(), "Plan active ho gaya"));
        return o;
    }

    /** Saare credit hire, requests poori, ads DONE, website (ho toh) deliver: tab COMPLETED. */
    @Transactional
    public void recheckCompletion(UUID orderId) {
        PlanOrder o = lock(orderId);
        if (o.getStatus() != OrderStatus.ACTIVE) {
            return;
        }
        long reserved = requests.sumReserved(o.getId(), HiringRules.DEAD);
        if (reserved < o.getVideoCount()) {
            return;
        }
        if (requests.countByOrderIdAndStatusIn(o.getId(), HiringRules.OPEN) > 0) {
            return;
        }
        if (videos.countPendingAds(o.getId(), HireStatus.COMPLETED, WorkStatus.DONE) > 0) {
            return;
        }
        if (services.countByOrderIdAndStatusNot(o.getId(), WorkStatus.DONE) > 0) {
            return;
        }
        o.setStatus(OrderStatus.COMPLETED);
        shops.findById(o.getShopId()).ifPresent(shop -> notifications.notify(shop.getUserId(),
                NotificationType.ORDER_COMPLETED, o.getPlanName() + " plan ka poora kaam ho gaya.",
                "/shop/orders/" + o.getId(), "ORDER_COMPLETED:" + o.getId(), "Plan poora hua"));
    }

    /** Expiry ke baad: koi khuli request nahi aur credit bache hain toh EXPIRED (refund nahi). */
    @Transactional
    public boolean expireIfDue(UUID orderId) {
        PlanOrder o = lock(orderId);
        Instant now = Instant.now();
        if (o.getStatus() != OrderStatus.ACTIVE || o.getExpiresAt() == null || o.getExpiresAt().isAfter(now)) {
            return false;
        }
        if (requests.countByOrderIdAndStatusIn(o.getId(), HiringRules.OPEN) > 0) {
            return false;
        }
        long reserved = requests.sumReserved(o.getId(), HiringRules.DEAD);
        if (reserved >= o.getVideoCount()) {
            return false;
        }
        o.setStatus(OrderStatus.EXPIRED);
        shops.findById(o.getShopId()).ifPresent(shop -> notifications.notify(shop.getUserId(),
                NotificationType.ORDER_EXPIRED,
                o.getPlanName() + " plan ki validity khatam ho gayi. Bache videos ab use nahi ho sakte.",
                "/shop/orders/" + o.getId(), "ORDER_EXPIRED:" + o.getId(), "Plan expire ho gaya"));
        return true;
    }
}