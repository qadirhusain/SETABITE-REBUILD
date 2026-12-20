package com.setabite.backend.hiring.entity;

import com.setabite.backend.common.entity.BaseEntity;
import com.setabite.backend.hiring.enums.HireStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "hire_requests")
public class HireRequest extends BaseEntity {

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "influencer_id", nullable = false, updatable = false)
    private UUID influencerId;

    @Column(name = "video_count", nullable = false, updatable = false)
    private int videoCount;

    @Column(name = "rate_paise", nullable = false, updatable = false)
    private long ratePaise;

    @Column(name = "extra_paise", nullable = false)
    private long extraPaise;

    @Column(name = "travel_paise")
    private Long travelPaise;

    @Column(name = "other_city", nullable = false, updatable = false)
    private boolean otherCity;

    @Column(length = 1000)
    private String brief;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private HireStatus status = HireStatus.REQUESTED;

    @Column(name = "respond_by")
    private Instant respondBy;

    @Column(name = "pay_by")
    private Instant payBy;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "dispute_note", length = 500)
    private String disputeNote;

    @Column(name = "cancelled_by")
    private UUID cancelledBy;

    @Column(name = "cancel_reason", length = 300)
    private String cancelReason;

    @Column(name = "reassigned_from_id")
    private UUID reassignedFromId;

    @Version
    private Long version;
}