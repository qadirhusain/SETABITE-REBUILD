package com.setabite.backend.payment.service;

import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.hiring.event.HireRequestCancelledEvent;
import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.notification.service.NotificationService;
import com.setabite.backend.payment.entity.Payment;
import com.setabite.backend.payment.entity.Refund;
import com.setabite.backend.payment.enums.PaymentStatus;
import com.setabite.backend.payment.enums.RefundStatus;
import com.setabite.backend.payment.event.PaymentFullyRefundedEvent;
import com.setabite.backend.payment.event.RefundProcessedEvent;
import com.setabite.backend.payment.razorpay.RazorpayClient;
import com.setabite.backend.payment.razorpay.RazorpayClient.RzpRefund;
import com.setabite.backend.payment.repository.InvoiceRepository;
import com.setabite.backend.payment.repository.PaymentRepository;
import com.setabite.backend.payment.repository.RefundRepository;
import com.setabite.backend.user.enums.Role;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Objects;
import java.util.UUID;

/** Razorpay call transaction ke bahar, result alag transaction mein. */
@Service
@RequiredArgsConstructor
public class RefundService {

    private static final int MAX_ATTEMPTS = 5;

    private final RefundRepository refunds;
    private final PaymentRepository payments;
    private final RazorpayClient razorpay;
    private final NotificationService notifications;
    private final UserRepository users;
    private final TransactionTemplate tx;
    private final ApplicationEventPublisher events;
    private final InvoiceRepository invoices;

    public void process(UUID refundId) {
        Refund r = refunds.findById(refundId).orElse(null);
        if (r == null || r.getStatus() != RefundStatus.PENDING) {
            return;
        }
        if (r.getRazorpayRefundId() != null) {
            apply(refundId, razorpay.fetchRefund(r.getRazorpayRefundId()));
            return;
        }
        try {
            // key = refund ki id: timeout ke baad retry par dobara paisa nahi jayega
            apply(refundId, razorpay.refund(r.getRazorpayPaymentId(), r.getAmountPaise(), refundId.toString()));
        } catch (RuntimeException e) {
            failedAttempt(refundId, String.valueOf(e.getMessage()));
            throw e;
        }
    }

    /** Job aur webhook dono yahin aate hain. PENDING se hi aage badhta hai. */
    public void apply(UUID refundId, RzpRefund rzp) {
        tx.executeWithoutResult(s -> {
            UUID paymentId = refunds.findById(refundId).map(Refund::getPaymentId).orElse(null);
            if (paymentId == null) {
                return;
            }
            Payment p = payments.findByIdForUpdate(paymentId).orElseThrow();
            Refund r = refunds.findById(refundId).orElseThrow();
            if (r.getStatus() != RefundStatus.PENDING) {
                return;
            }
            r.setRazorpayRefundId(rzp.id());
            if ("processed".equals(rzp.status())) {
                processed(p, r);
            } else if ("failed".equals(rzp.status())) {
                failed(p, r, "Razorpay ne refund fail kiya");
            }
        });
    }

    private void processed(Payment p, Refund r) {
        r.setStatus(RefundStatus.PROCESSED);
        r.setLastError(null);
        refunds.flush();
        if (Objects.equals(p.getRazorpayPaymentId(), r.getRazorpayPaymentId())) {
            long done = refunds.sumAmount(p.getId(), r.getRazorpayPaymentId(), RefundStatus.PROCESSED);
            p.setStatus(done >= p.getAmountPaise() ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED);
        }
        events.publishEvent(new RefundProcessedEvent(r.getId()));
        if (p.getStatus() == PaymentStatus.REFUNDED) {
            events.publishEvent(new PaymentFullyRefundedEvent(p.getId()));
        }
        notifications.notify(p.getUserId(), NotificationType.REFUND_PROCESSED,
                "Rs " + r.getAmountPaise() / 100 + " refund ho gaya. Bank mein dikhne mein 5-7 din lag sakte hain.",
                "/shop/payments", "REFUND_DONE:" + r.getId(), "Refund ho gaya");
    }

    private void failed(Payment p, Refund r, String why) {
        r.setStatus(RefundStatus.FAILED);
        r.setLastError(why.length() > 500 ? why.substring(0, 500) : why);
        if (Objects.equals(p.getRazorpayPaymentId(), r.getRazorpayPaymentId())) {
            p.setRefundedPaise(Math.max(p.getRefundedPaise() - r.getAmountPaise(), 0L));
        }
        users.findByRole(Role.ADMIN).forEach(a -> notifications.notify(a.getId(), NotificationType.PAYMENT_ALERT,
                "Refund fail hua: razorpay payment " + r.getRazorpayPaymentId(), "/admin/refunds",
                "REFUND_FAILED:" + r.getId() + ":" + a.getId(), "Refund fail hua"));
    }

    private void failedAttempt(UUID refundId, String error) {
        tx.executeWithoutResult(s -> {
            UUID paymentId = refunds.findById(refundId).map(Refund::getPaymentId).orElseThrow();
            Payment p = payments.findByIdForUpdate(paymentId).orElseThrow();
            Refund r = refunds.findById(refundId).orElseThrow();
            if (r.getStatus() != RefundStatus.PENDING) {
                return;
            }
            r.setAttempts(r.getAttempts() + 1);
            r.setLastError(error.length() > 500 ? error.substring(0, 500) : error);
            if (r.getAttempts() >= MAX_ATTEMPTS) {
                failed(p, r, error);
            }
        });
    }

    /** p locked hona chahiye. Sirf row banata hai, job bhejta hai. */
    public void queue(Payment p, long amount, String reason, String dedupeKey, UUID adminId) {
        if (amount <= 0 || refunds.existsByDedupeKey(dedupeKey)) {
            return;
        }
        Refund r = new Refund();
        r.setPaymentId(p.getId());
        r.setRazorpayPaymentId(p.getRazorpayPaymentId());
        r.setAmountPaise(amount);
        r.setReason(reason);
        r.setInitiatedBy(adminId);
        r.setDedupeKey(dedupeKey);
        refunds.save(r);
        p.setRefundedPaise(p.getRefundedPaise() + amount);
        notifications.notify(p.getUserId(), NotificationType.REFUND_INITIATED,
                "Rs " + amount / 100 + " ka refund shuru kiya gaya hai.",
                "/shop/payments", "REFUND:" + dedupeKey, "Refund shuru hua");
    }

    /** Hire request cancel hui aur extra fee di ja chuki thi: poora refund. */
    @EventListener
    @Transactional
    public void onHireCancelled(HireRequestCancelledEvent event) {
        payments.findByHireRequestId(event.hireRequestId()).stream()
                .filter(x -> x.getStatus() == PaymentStatus.CAPTURED
                        || x.getStatus() == PaymentStatus.PARTIALLY_REFUNDED)
                .filter(x -> invoices.findByPaymentId(x.getId()).isPresent())
                .findFirst()
                .flatMap(x -> payments.findByIdForUpdate(x.getId()))
                .ifPresent(p -> queue(p, p.getAmountPaise() - p.getRefundedPaise(), "Hire request cancel hui",
                        "HIRECANCEL:" + p.getId(), null));
    }

    /** Admin retry. Razorpay id na ho toh wahi row (same idempotency key), warna nayi row. */
    @Transactional
    public void retry(UUID adminId, UUID refundId) {
        UUID paymentId = refunds.findById(refundId).map(Refund::getPaymentId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "REFUND_NOT_FOUND", "Refund nahi mila"));
        Payment p = payments.findByIdForUpdate(paymentId).orElseThrow();
        Refund old = refunds.findById(refundId).orElseThrow();
        if (old.getStatus() != RefundStatus.FAILED) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_FAILED", "Sirf FAILED refund retry hota hai");
        }
        boolean ownMoney = Objects.equals(p.getRazorpayPaymentId(), old.getRazorpayPaymentId());
        if (ownMoney && p.getRefundedPaise() + old.getAmountPaise() > p.getAmountPaise()) {
            throw new ApiException(HttpStatus.CONFLICT, "REFUND_TOO_LARGE", "Itna amount refund ke liye bacha nahi");
        }
        String key = "RETRY:" + old.getId();
        if (old.getRazorpayRefundId() == null) {
            old.setStatus(RefundStatus.PENDING);
            old.setAttempts(0);
        } else if (refunds.existsByDedupeKey(key)) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_RETRIED", "Iska retry ho chuka hai");
        } else {
            Refund r = new Refund();
            r.setPaymentId(p.getId());
            r.setRazorpayPaymentId(old.getRazorpayPaymentId());
            r.setAmountPaise(old.getAmountPaise());
            r.setReason(old.getReason());
            r.setInitiatedBy(adminId);
            r.setDedupeKey(key);
            refunds.save(r);
        }
        if (ownMoney) {
            p.setRefundedPaise(p.getRefundedPaise() + old.getAmountPaise());
        }
    }

    @Transactional
    public void external(RzpRefund rzp) {
        Payment found = payments.findByRazorpayPaymentId(rzp.paymentId()).orElse(null);
        if (found == null) {
            return;
        }
        Payment p = payments.findByIdForUpdate(found.getId()).orElseThrow();
        if (refunds.findByRazorpayRefundId(rzp.id()).isPresent()) {
            return;
        }
        if (refunds.existsByRazorpayPaymentIdAndStatus(rzp.paymentId(), RefundStatus.PENDING)) {
            // shayad hamara hi refund hai jiski id abhi save nahi hui: baad mein retry
            throw new ApiException(HttpStatus.CONFLICT, "REFUND_IN_PROGRESS", "Webhook baad mein process hoga");
        }
        Refund r = new Refund();
        r.setPaymentId(p.getId());
        r.setRazorpayPaymentId(rzp.paymentId());
        r.setRazorpayRefundId(rzp.id());
        r.setAmountPaise(rzp.amount());
        r.setReason("Razorpay dashboard se refund");
        r.setDedupeKey("EXT:" + rzp.id());
        refunds.save(r);
        p.setRefundedPaise(Math.min(p.getRefundedPaise() + rzp.amount(), p.getAmountPaise()));
        processed(p, r);
    }
}