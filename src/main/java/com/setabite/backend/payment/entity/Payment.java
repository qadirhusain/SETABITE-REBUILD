package com.setabite.backend.payment.entity;

import com.setabite.backend.common.entity.BaseEntity;
import com.setabite.backend.payment.enums.PaymentPurpose;
import com.setabite.backend.payment.enums.PaymentStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "payments")
public class Payment extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentPurpose purpose;

    @Column(name = "plan_order_id", updatable = false)
    private UUID planOrderId;

    @Column(name = "hire_request_id", updatable = false)
    private UUID hireRequestId;

    @Column(name = "amount_paise", nullable = false, updatable = false)
    private long amountPaise;

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "razorpay_order_id", nullable = false, updatable = false, length = 40)
    private String razorpayOrderId;

    @Column(name = "razorpay_payment_id", length = 40)
    private String razorpayPaymentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status = PaymentStatus.CREATED;

    @Column(name = "refunded_paise", nullable = false)
    private long refundedPaise;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "captured_at")
    private Instant capturedAt;

    @Version
    private Long version;

    @Column(name = "last_checked_at")
    private Instant lastCheckedAt;

    @Column(name = "disputed_at")
    private Instant disputedAt;
}