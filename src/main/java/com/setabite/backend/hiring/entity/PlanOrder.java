package com.setabite.backend.hiring.entity;

import com.setabite.backend.common.entity.BaseEntity;
import com.setabite.backend.hiring.enums.OrderStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "plan_orders")
public class PlanOrder extends BaseEntity {

    @Column(name = "shop_id", nullable = false, updatable = false)
    private UUID shopId;

    @Column(name = "plan_id", nullable = false, updatable = false)
    private UUID planId;

    @Column(name = "plan_name", nullable = false, length = 50)
    private String planName;

    @Column(name = "price_paise", nullable = false)
    private long pricePaise;

    @Column(name = "video_count", nullable = false)
    private int videoCount;

    @Column(name = "views_per_video", nullable = false)
    private int viewsPerVideo;

    @Column(name = "website_included", nullable = false)
    private boolean websiteIncluded;

    @Column(name = "validity_days", nullable = false)
    private int validityDays;

    @Column(name = "per_video_cap_paise", nullable = false)
    private long perVideoCapPaise;

    @Column(name = "max_per_influencer", nullable = false)
    private int maxPerInfluencer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status = OrderStatus.PENDING_PAYMENT;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Version
    private Long version;
}