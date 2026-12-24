package com.setabite.backend.payment.service;

import com.setabite.backend.audit.service.AuditService;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.hiring.entity.HireRequest;
import com.setabite.backend.hiring.entity.PlanOrder;
import com.setabite.backend.hiring.enums.HireStatus;
import com.setabite.backend.hiring.enums.OrderStatus;
import com.setabite.backend.hiring.enums.VideoStatus;
import com.setabite.backend.hiring.repository.HireRequestRepository;
import com.setabite.backend.hiring.repository.HireVideoRepository;
import com.setabite.backend.hiring.service.HireRequestService;
import com.setabite.backend.hiring.service.HiringRules;
import com.setabite.backend.hiring.service.OrderLifecycleService;
import com.setabite.backend.payment.entity.Payment;
import com.setabite.backend.payment.enums.PaymentPurpose;
import com.setabite.backend.payment.enums.PaymentStatus;
import com.setabite.backend.payment.event.PaymentFullyRefundedEvent;
import com.setabite.backend.payment.repository.InvoiceRepository;
import com.setabite.backend.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrderCloseService {

    private static final EnumSet<VideoStatus> DELIVERED = EnumSet.of(VideoStatus.APPROVED, VideoStatus.POSTED);

    private final OrderLifecycleService lifecycle;
    private final HireRequestRepository requests;
    private final HireVideoRepository videos;
    private final HireRequestService hireRequests;
    private final PaymentRepository payments;
    private final InvoiceRepository invoices;
    private final RefundService refundService;
    private final AuditService audit;

    /** Poora refund (admin ya dashboard se): jo cheez kharidi thi wo band. */
    @EventListener
    public void onFullRefund(PaymentFullyRefundedEvent event) {
        Payment p = payments.findById(event.paymentId()).orElseThrow();
        if (invoices.findByPaymentId(p.getId()).isEmpty()) {
            return;                                   // ye payment laga hi nahi tha
        }
        if (p.getPurpose() == PaymentPurpose.EXTRA_FEE) {
            HireRequest r = requests.findByIdForUpdate(p.getHireRequestId()).orElseThrow();
            if (HiringRules.OPEN.contains(r.getStatus())) {
                stop(r, "Extra fee refund ho gayi");
            }
            return;
        }
        PlanOrder o = lifecycle.lock(p.getPlanOrderId());
        if (o.getStatus() == OrderStatus.ACTIVE) {
            for (UUID id : requests.findIdsByOrderAndStatuses(o.getId(), HiringRules.OPEN)) {
                stop(requests.findByIdForUpdate(id).orElseThrow(), "Plan ka refund ho gaya");
            }
        }
        if (o.getStatus() != OrderStatus.COMPLETED) {
            o.setStatus(OrderStatus.REFUNDED);
        }
    }

    /** Admin: aadha use hua plan band karo. amount null = bache videos ka pro-rata. */
    @Transactional
    public void close(UUID adminId, UUID orderId, Long amount, String reason) {
        PlanOrder o = lifecycle.lock(orderId);
        if (o.getStatus() != OrderStatus.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_ACTIVE", "Sirf ACTIVE order close hota hai");
        }
        for (UUID id : requests.findIdsByOrderAndStatuses(orderId, HiringRules.OPEN)) {
            HireRequest r = requests.findByIdForUpdate(id).orElseThrow();
            if (videos.countByHireRequestIdAndStatusIn(id, DELIVERED) > 0) {
                throw new ApiException(HttpStatus.CONFLICT, "HAS_APPROVED_VIDEOS",
                        "Approved videos wali request pehle dispute resolve se band karo");
            }
            hireRequests.cancelInternal(r, HireStatus.CANCELLED, adminId, "Order close: " + reason.trim());
        }
        Payment found = payments.findByPlanOrderId(orderId).stream()
                .filter(x -> x.getStatus() == PaymentStatus.CAPTURED
                        || x.getStatus() == PaymentStatus.PARTIALLY_REFUNDED)
                .filter(x -> invoices.findByPaymentId(x.getId()).isPresent())
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "NO_PAYMENT", "Online payment nahi mila"));
        Payment p = payments.findByIdForUpdate(found.getId()).orElseThrow();

        long unused = Math.max(o.getVideoCount() - requests.sumReserved(orderId, HiringRules.DEAD), 0);
        long value = amount != null ? amount : p.getAmountPaise() * unused / o.getVideoCount();
        if (value > p.getAmountPaise() - p.getRefundedPaise()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REFUND_TOO_LARGE", "Amount bache paise se zyada hai");
        }
        o.setStatus(OrderStatus.REFUNDED);
        if (value >= 100) {
            refundService.queue(p, value, reason.trim(), "CLOSE:" + orderId, adminId);
        }
        audit.log(adminId, "ORDER_CLOSED", "PLAN_ORDER", orderId, "ACTIVE",
                "REFUNDED " + value + " paise, reason=" + reason.trim());
    }

    /** 24 ghante se unpaid order band. Baad mein paisa aaya toh auto refund. */
    @Transactional
    public void expireUnpaid(UUID orderId, Instant before) {
        PlanOrder o = lifecycle.lock(orderId);
        if (o.getStatus() != OrderStatus.PENDING_PAYMENT || o.getCreatedAt().isAfter(before)) {
            return;
        }
        o.setStatus(OrderStatus.CANCELLED);
        payments.findByPlanOrderId(orderId).stream()
                .filter(p -> p.getStatus() == PaymentStatus.CREATED || p.getStatus() == PaymentStatus.FAILED)
                .forEach(p -> p.setStatus(PaymentStatus.CANCELLED));
    }

    // approved videos hain toh influencer ka paisa banta hai: admin dekhe
    private void stop(HireRequest r, String reason) {
        if (videos.countByHireRequestIdAndStatusIn(r.getId(), DELIVERED) > 0) {
            r.setStatus(HireStatus.DISPUTED);
            r.setDisputeNote(reason + ": admin dekhe");
        } else {
            hireRequests.cancelInternal(r, HireStatus.CANCELLED, null, reason);
        }
    }
}