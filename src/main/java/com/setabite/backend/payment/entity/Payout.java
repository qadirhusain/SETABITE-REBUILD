package com.setabite.backend.payment.entity;

import com.setabite.backend.common.entity.BaseEntity;
import com.setabite.backend.payment.enums.PayoutStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "payouts")
public class Payout extends BaseEntity {

    @Column(name = "hire_request_id", nullable = false, updatable = false)
    private UUID hireRequestId;

    @Column(name = "influencer_id", nullable = false, updatable = false)
    private UUID influencerId;

    @Column(name = "amount_paise", nullable = false, updatable = false)
    private long amountPaise;

    @Column(name = "upi_id", length = 100)
    private String upiId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PayoutStatus status = PayoutStatus.PENDING;

    @Column(name = "upi_reference", length = 50)
    private String upiReference;

    @Column(name = "paid_by")
    private UUID paidBy;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Version
    private Long version;
}