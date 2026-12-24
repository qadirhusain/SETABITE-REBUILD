package com.setabite.backend.payment.service;

import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.hiring.entity.HireRequest;
import com.setabite.backend.hiring.entity.PlanOrder;
import com.setabite.backend.hiring.enums.OrderStatus;
import com.setabite.backend.hiring.repository.HireRequestRepository;
import com.setabite.backend.hiring.repository.PlanOrderRepository;
import com.setabite.backend.hiring.service.HireRequestService;
import com.setabite.backend.payment.dto.PaymentDtos.*;
import com.setabite.backend.payment.entity.Payment;
import com.setabite.backend.payment.enums.PaymentPurpose;
import com.setabite.backend.payment.enums.PaymentStatus;
import com.setabite.backend.payment.razorpay.RazorpayClient;
import com.setabite.backend.payment.razorpay.RazorpayClient.RzpOrder;
import com.setabite.backend.payment.razorpay.RazorpayClient.RzpPayment;
import com.setabite.backend.payment.repository.PaymentRepository;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Yahan @Transactional jaan-boojh kar nahi hai: Razorpay call DB transaction ke bahar honi chahiye. */
@Service
@RequiredArgsConstructor
public class CheckoutService {

    private static final EnumSet<PaymentStatus> OPEN = EnumSet.of(PaymentStatus.CREATED, PaymentStatus.FAILED);

    private final PaymentRepository payments;
    private final PlanOrderRepository orders;
    private final HireRequestRepository requests;
    private final ShopProfileRepository shops;
    private final HireRequestService hireRequests;
    private final PaymentCaptureService captureService;
    private final RazorpayClient razorpay;
    private final TransactionTemplate tx;

    public CheckoutResponse payPlan(UUID userId, UUID orderId) {
        UUID shopId = shops.findByUserId(userId).orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "SHOP_NOT_FOUND", "Pehle shop profile banao")).getId();
        PlanOrder o = orders.findById(orderId).filter(x -> x.getShopId().equals(shopId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order nahi mila"));
        if (o.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_PAYABLE",
                    "Is order ka payment ab nahi liya ja sakta");
        }
        return checkout(userId, PaymentPurpose.PLAN, o.getId(), o.getPricePaise(), o.getPlanName() + " plan",
                () -> payments.findFirstByPlanOrderIdAndStatusIn(o.getId(), OPEN));
    }

    public CheckoutResponse payExtra(UUID userId, UUID requestId) {
        long amount = hireRequests.extraPayableFor(userId, requestId);     // ownership aur status check andar
        HireRequest r = requests.findById(requestId).orElseThrow();
        if (!r.getPayBy().isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_WINDOW_OVER", "Payment ka time khatam ho gaya");
        }
        return checkout(userId, PaymentPurpose.EXTRA_FEE, r.getId(), amount, "Extra influencer fee",
                () -> payments.findFirstByHireRequestIdAndStatusIn(r.getId(), OPEN));
    }

    public VerifyResponse verify(UUID userId, VerifyRequest req) {
        Payment p = payments.findByRazorpayOrderId(req.razorpayOrderId())
                .filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "Payment nahi mila"));
        if (!razorpay.validCheckoutSignature(req.razorpayOrderId(), req.razorpayPaymentId(),
                req.razorpaySignature())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SIGNATURE", "Payment verify nahi hua");
        }
        // signature mein amount nahi hota: Razorpay se hi poochte hain
        Optional<RzpPayment> captured = razorpay.paymentsOfOrder(req.razorpayOrderId()).stream()
                .filter(x -> x.id().equals(req.razorpayPaymentId()) && "captured".equals(x.status()))
                .findFirst();
        captured.ifPresent(captureService::capture);

        Payment fresh = payments.findById(p.getId()).orElseThrow();
        String message = switch (fresh.getStatus()) {
            case CAPTURED -> fresh.getRefundedPaise() > 0
                    ? "Payment mila par lag nahi paaya, refund hoga" : "Payment ho gaya";
            case REFUNDED, PARTIALLY_REFUNDED -> "Payment refund ho chuka hai";
            default -> "Payment confirm ho raha hai, thodi der mein status dekho";
        };
        return new VerifyResponse(fresh.getId(), fresh.getStatus(), message);
    }

    private CheckoutResponse checkout(UUID userId, PaymentPurpose purpose, UUID targetId, long amount,
                                      String description, Supplier<Optional<Payment>> openPayment) {
        Payment existing = openPayment.get().orElse(null);
        if (existing != null && existing.getAmountPaise() == amount) {
            return response(existing, description);
        }
        RzpOrder rzp = razorpay.createOrder(amount, UUID.randomUUID().toString(),
                Map.of("purpose", purpose.name(), "targetId", targetId.toString()));
        try {
            Payment saved = tx.execute(status -> {
                openPayment.get().ifPresent(old -> {          // amount badal gaya: purana band
                    old.setStatus(PaymentStatus.CANCELLED);
                    payments.flush();
                });
                Payment p = new Payment();
                p.setUserId(userId);
                p.setPurpose(purpose);
                if (purpose == PaymentPurpose.PLAN) {
                    p.setPlanOrderId(targetId);
                } else {
                    p.setHireRequestId(targetId);
                }
                p.setAmountPaise(amount);
                p.setRazorpayOrderId(rzp.id());
                return payments.saveAndFlush(p);
            });
            return response(saved, description);
        } catch (DataIntegrityViolationException e) {         // do tab se "Pay": pehle wala use karo
            return openPayment.get().map(p -> response(p, description)).orElseThrow(() -> e);
        }
    }

    private CheckoutResponse response(Payment p, String description) {
        return new CheckoutResponse(p.getId(), razorpay.keyId(), p.getRazorpayOrderId(), p.getAmountPaise(),
                p.getCurrency(), description);
    }
}