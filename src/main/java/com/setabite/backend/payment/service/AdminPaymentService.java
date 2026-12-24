package com.setabite.backend.payment.service;

import com.setabite.backend.audit.service.AuditService;
import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.hiring.enums.OrderStatus;
import com.setabite.backend.hiring.repository.PlanOrderRepository;
import com.setabite.backend.payment.dto.PaymentDtos.*;
import com.setabite.backend.payment.entity.Payment;
import com.setabite.backend.payment.entity.Refund;
import com.setabite.backend.payment.enums.PaymentPurpose;
import com.setabite.backend.payment.enums.PaymentStatus;
import com.setabite.backend.payment.enums.RefundStatus;
import com.setabite.backend.payment.razorpay.RazorpayClient;
import com.setabite.backend.payment.repository.PaymentRepository;
import com.setabite.backend.payment.repository.RefundRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminPaymentService {

    private final PaymentRepository payments;
    private final RefundRepository refunds;
    private final PlanOrderRepository orders;
    private final RefundService refundService;
    private final PaymentCaptureService captureService;
    private final RazorpayClient razorpay;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PageResponse<AdminPaymentView> list(PaymentStatus status, int page, int size) {
        PageRequest pageable = pageable(page, size);
        Page<Payment> result = status == null ? payments.findAll(pageable) : payments.findByStatus(status, pageable);
        return PageResponse.of(result, result.getContent().stream().map(this::view).toList());
    }

    @Transactional(readOnly = true)
    public AdminPaymentDetail detail(UUID id) {
        Payment p = payments.findById(id).orElseThrow(this::notFound);
        return new AdminPaymentDetail(view(p),
                refunds.findByPaymentIdOrderByCreatedAtAsc(id).stream().map(this::refundView).toList());
    }

    @Transactional(readOnly = true)
    public PageResponse<RefundView> refundList(RefundStatus status, int page, int size) {
        PageRequest pageable = pageable(page, size);
        Page<Refund> result = status == null ? refunds.findAll(pageable) : refunds.findByStatus(status, pageable);
        return PageResponse.of(result, result.getContent().stream().map(this::refundView).toList());
    }

    @Transactional
    public AdminPaymentDetail refund(UUID adminId, UUID id, long amount, String reason) {
        Payment p = payments.findByIdForUpdate(id).orElseThrow(this::notFound);
        if (p.getStatus() != PaymentStatus.CAPTURED && p.getStatus() != PaymentStatus.PARTIALLY_REFUNDED) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_REFUNDABLE", "Is payment ka refund nahi ho sakta");
        }
        if (p.getPurpose() == PaymentPurpose.PLAN) {
            OrderStatus s = orders.findById(p.getPlanOrderId()).orElseThrow().getStatus();
            if (s == OrderStatus.ACTIVE || s == OrderStatus.PENDING_PAYMENT) {
                throw new ApiException(HttpStatus.CONFLICT, "ORDER_STILL_OPEN", "Pehle order cancel karo");
            }
        }
        if (refunds.existsByPaymentIdAndStatus(id, RefundStatus.PENDING)) {
            throw new ApiException(HttpStatus.CONFLICT, "REFUND_IN_PROGRESS", "Ek refund pehle se chal raha hai");
        }
        if (amount > p.getAmountPaise() - p.getRefundedPaise()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REFUND_TOO_LARGE", "Amount bache paise se zyada hai");
        }
        refundService.queue(p, amount, reason.trim(), "ADMIN:" + UUID.randomUUID(), adminId);
        audit.log(adminId, "PAYMENT_REFUND", "PAYMENT", p.getId(), p.getStatus().name(),
                amount + " paise, reason=" + reason.trim());
        refunds.flush();
        return detail(id);
    }

    /** Razorpay se status pooch kar capture. Transaction ke bahar. */
    public AdminPaymentDetail sync(UUID id) {
        Payment p = payments.findById(id).orElseThrow(this::notFound);
        razorpay.paymentsOfOrder(p.getRazorpayOrderId()).stream()
                .filter(x -> "captured".equals(x.status()))
                .forEach(captureService::capture);
        return detail(id);
    }

    private AdminPaymentView view(Payment p) {
        return new AdminPaymentView(p.getId(), p.getUserId(), p.getPurpose(), p.getPlanOrderId(),
                p.getHireRequestId(), p.getAmountPaise(), p.getRefundedPaise(), p.getStatus(),
                p.getRazorpayOrderId(), p.getRazorpayPaymentId(), p.getFailureReason(), p.getCreatedAt());
    }

    private RefundView refundView(Refund r) {
        return new RefundView(r.getId(), r.getPaymentId(), r.getAmountPaise(), r.getStatus(), r.getReason(),
                r.getRazorpayRefundId(), r.getAttempts(), r.getLastError(), r.getCreatedAt());
    }

    private PageRequest pageable(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100), Sort.by("createdAt").descending());
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "Payment nahi mila");
    }
}