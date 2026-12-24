package com.setabite.backend.payment.service;

import com.setabite.backend.hiring.entity.HireRequest;
import com.setabite.backend.hiring.entity.PlanOrder;
import com.setabite.backend.hiring.enums.HireStatus;
import com.setabite.backend.hiring.enums.OrderStatus;
import com.setabite.backend.hiring.repository.HireRequestRepository;
import com.setabite.backend.hiring.service.HireRequestService;
import com.setabite.backend.hiring.service.HiringRules;
import com.setabite.backend.hiring.service.OrderLifecycleService;
import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.notification.service.NotificationService;
import com.setabite.backend.payment.entity.Payment;
import com.setabite.backend.payment.entity.Refund;
import com.setabite.backend.payment.enums.PaymentPurpose;
import com.setabite.backend.payment.enums.PaymentStatus;
import com.setabite.backend.payment.enums.PayoutStatus;
import com.setabite.backend.payment.event.PaymentCapturedEvent;
import com.setabite.backend.payment.razorpay.RazorpayClient.RzpPayment;
import com.setabite.backend.payment.repository.PaymentRepository;
import com.setabite.backend.payment.repository.PayoutRepository;
import com.setabite.backend.payment.repository.RefundRepository;
import com.setabite.backend.user.enums.Role;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentCaptureService {

    private final PaymentRepository payments;
    private final RefundRepository refunds;
    private final HireRequestRepository requests;
    private final HireRequestService hireRequests;
    private final OrderLifecycleService lifecycle;
    private final NotificationService notifications;
    private final UserRepository users;
    private final ApplicationEventPublisher events;
    private final PayoutRepository payouts;

    /** Do baar, ya do jagah se ek saath call safe (payment row lock). */
    @Transactional
    public void capture(RzpPayment rzp) {
        Payment p = payments.lockByRazorpayOrderId(rzp.orderId()).orElse(null);
        if (p == null) {
            log.warn("Capture: hamara payment nahi mila, razorpay order {}", rzp.orderId());
            return;
        }
        if (p.getRazorpayPaymentId() != null) {
            if (!Objects.equals(p.getRazorpayPaymentId(), rzp.id())) {
                queueRefund(p, rzp.id(), rzp.amount(), "Ek order par dobara payment", "DUP:" + rzp.id());
            }
            return;
        }

        boolean mismatch = rzp.amount() != p.getAmountPaise() || !p.getCurrency().equalsIgnoreCase(rzp.currency());
        boolean cancelled = p.getStatus() == PaymentStatus.CANCELLED;
        p.setRazorpayPaymentId(rzp.id());
        p.setStatus(PaymentStatus.CAPTURED);
        p.setCapturedAt(Instant.now());
        p.setFailureReason(mismatch ? "Amount mismatch: mila " + rzp.amount() + " " + rzp.currency() : null);

        if (!mismatch && !cancelled && apply(p)) {
            events.publishEvent(new PaymentCapturedEvent(p.getId()));
            return;
        }
        if (mismatch) {
            alertAdmins("Payment amount mismatch, auto refund: " + rzp.id(), "MISMATCH:" + rzp.id());
        }
        p.setRefundedPaise(rzp.amount());
        queueRefund(p, rzp.id(), rzp.amount(),
                mismatch ? "Amount match nahi hua" : "Order/request ab payment ke layak nahi",
                "NOAPPLY:" + rzp.id());
    }

    /** payment.failed: sirf khula payment. CAPTURED kabhi wapas FAILED nahi hota. */
    @Transactional
    public void failed(RzpPayment rzp) {
        payments.lockByRazorpayOrderId(rzp.orderId()).ifPresent(p -> {
            if (p.getStatus() != PaymentStatus.CREATED && p.getStatus() != PaymentStatus.FAILED) {
                return;
            }
            p.setStatus(PaymentStatus.FAILED);
            String why = rzp.errorDescription() == null ? "Payment fail hua" : rzp.errorDescription();
            p.setFailureReason(why.length() > 500 ? why.substring(0, 500) : why);
        });
    }

    // Status pehle check karte hain: activate/markExtraPaid ka exception poori transaction rollback kar deta
    private boolean apply(Payment p) {
        if (!users.existsByIdAndDisabledAtIsNull(p.getUserId())) {
            return false;                       // disabled user: refund
        }
        if (p.getPurpose() == PaymentPurpose.PLAN) {
            PlanOrder o = lifecycle.lock(p.getPlanOrderId());
            if (o.getStatus() != OrderStatus.PENDING_PAYMENT) {
                return false;
            }
            lifecycle.activate(o.getId());
            return true;
        }
        HireRequest r = requests.findByIdForUpdate(p.getHireRequestId()).orElseThrow();
        Long payable = HiringRules.extraPayable(r);
        if (r.getStatus() != HireStatus.AWAITING_PAYMENT || payable == null || payable != p.getAmountPaise()) {
            return false;
        }
        hireRequests.markExtraPaid(r.getId());
        return true;
    }

    /** Sirf row banata hai; Razorpay ko bhejne wala kaam RefundService + job karta hai. */
    private void queueRefund(Payment p, String razorpayPaymentId, long amount, String reason, String dedupeKey) {
        if (refunds.existsByDedupeKey(dedupeKey)) {
            return;
        }
        Refund r = new Refund();
        r.setPaymentId(p.getId());
        r.setRazorpayPaymentId(razorpayPaymentId);
        r.setAmountPaise(amount);
        r.setReason(reason);
        r.setDedupeKey(dedupeKey);
        refunds.save(r);
        notifications.notify(p.getUserId(), NotificationType.REFUND_INITIATED,
                "Rs " + amount / 100 + " ka refund shuru kiya gaya hai. " + reason + ".",
                "/shop/payments", "REFUND:" + dedupeKey, "Refund shuru hua");
    }

    private void alertAdmins(String message, String key) {
        users.findByRole(Role.ADMIN).forEach(a -> notifications.notify(a.getId(), NotificationType.PAYMENT_ALERT,
                message, "/admin/payments", "PAYMENT_ALERT:" + key + ":" + a.getId(), "Payment check karo"));
    }

    @Transactional
    public void disputed(RzpPayment rzp) {
        payments.lockByRazorpayOrderId(rzp.orderId()).ifPresent(p -> {
            p.setDisputedAt(Instant.now());
            if (p.getPurpose() == PaymentPurpose.PLAN) {
                payouts.moveByOrder(p.getPlanOrderId(), PayoutStatus.PENDING, PayoutStatus.ON_HOLD);
            } else {
                payouts.moveByRequest(p.getHireRequestId(), PayoutStatus.PENDING, PayoutStatus.ON_HOLD);
            }
        });
        alertAdmins("Bank dispute, payout hold kar diye: " + rzp.id(), "DISPUTE:" + rzp.id());
    }

    /** Dispute jeet gaye: flag hatao. Payout admin khud release kare. */
    @Transactional
    public void disputeWon(RzpPayment rzp) {
        payments.lockByRazorpayOrderId(rzp.orderId()).ifPresent(p -> p.setDisputedAt(null));
    }
}