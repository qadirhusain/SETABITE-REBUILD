package com.setabite.backend.payment.entity;

import com.setabite.backend.common.entity.BaseEntity;
import com.setabite.backend.payment.enums.RefundStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "refunds")
public class Refund extends BaseEntity {

    @Column(name = "payment_id", nullable = false, updatable = false)
    private UUID paymentId;

    @Column(name = "razorpay_payment_id", nullable = false, updatable = false, length = 40)
    private String razorpayPaymentId;

    @Column(name = "amount_paise", nullable = false, updatable = false)
    private long amountPaise;

    @Column(name = "razorpay_refund_id", length = 40)
    private String razorpayRefundId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RefundStatus status = RefundStatus.PENDING;

    @Column(nullable = false, length = 300)
    private String reason;

    @Column(name = "initiated_by")
    private UUID initiatedBy;

    @Column(name = "dedupe_key", nullable = false, updatable = false, length = 100)
    private String dedupeKey;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Version
    private Long version;
}