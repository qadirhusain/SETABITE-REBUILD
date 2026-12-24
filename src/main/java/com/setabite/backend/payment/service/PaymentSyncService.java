package com.setabite.backend.payment.service;

import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.payment.dto.PaymentDtos.VerifyResponse;
import com.setabite.backend.payment.entity.Payment;
import com.setabite.backend.payment.enums.PaymentStatus;
import com.setabite.backend.payment.razorpay.RazorpayClient;
import com.setabite.backend.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentSyncService {

    private final PaymentRepository payments;
    private final RazorpayClient razorpay;
    private final PaymentCaptureService captureService;

    public void syncOrder(String razorpayOrderId) {
        razorpay.paymentsOfOrder(razorpayOrderId).stream()
                .filter(x -> "captured".equals(x.status()))
                .forEach(captureService::capture);
    }

    public void syncPlanOrder(UUID orderId) {
        payments.findByPlanOrderId(orderId).forEach(p -> syncOrder(p.getRazorpayOrderId()));
    }

    public void syncHire(UUID requestId) {
        payments.findByHireRequestId(requestId).forEach(p -> syncOrder(p.getRazorpayOrderId()));
    }

    /** User wapas aaya: khula payment ho toh turant Razorpay se poochho. */
    public VerifyResponse status(UUID userId, UUID paymentId) {
        Payment p = payments.findById(paymentId).filter(x -> x.getUserId().equals(userId)).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "Payment nahi mila"));
        if (p.getStatus() == PaymentStatus.CREATED || p.getStatus() == PaymentStatus.FAILED) {
            syncOrder(p.getRazorpayOrderId());
            p = payments.findById(paymentId).orElseThrow();
        }
        return new VerifyResponse(p.getId(), p.getStatus(), "Status: " + p.getStatus());
    }
}