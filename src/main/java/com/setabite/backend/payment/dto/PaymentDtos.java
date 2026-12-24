package com.setabite.backend.payment.dto;

import com.setabite.backend.payment.enums.PaymentPurpose;
import com.setabite.backend.payment.enums.PaymentStatus;
import com.setabite.backend.payment.enums.PayoutStatus;
import com.setabite.backend.payment.enums.RefundStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PaymentDtos {

    private PaymentDtos() {
    }

    public record CheckoutResponse(UUID paymentId, String keyId, String razorpayOrderId, long amountPaise,
                                   String currency, String description) {
    }

    public record VerifyRequest(@NotBlank String razorpayOrderId, @NotBlank String razorpayPaymentId,
                                @NotBlank String razorpaySignature) {
    }

    public record VerifyResponse(UUID paymentId, PaymentStatus status, String message) {
    }

    public record PaymentView(UUID id, PaymentPurpose purpose, UUID planOrderId, UUID hireRequestId,
                              long amountPaise, long refundedPaise, PaymentStatus status,
                              String invoiceNumber, Instant createdAt) {
    }

    public record InvoiceView(String invoiceNumber, Instant date, String description,
                              String sellerName, String sellerGstin, String sellerAddress,
                              String buyerName, String buyerAddress, String buyerState, String buyerGstin,
                              long basePaise, long cgstPaise, long sgstPaise, long igstPaise, long totalPaise) {
    }

    public record RefundRequest(@Min(100) long amountPaise, @NotBlank @Size(max = 300) String reason) {
    }

    public record MarkPaidRequest(@NotBlank @Pattern(regexp = "^\\s*[A-Za-z0-9-]{8,48}\\s*$",
            message = "UPI reference 8 se 48 letters/numbers ka hona chahiye") String upiReference) {
    }

    public record AdminPaymentView(UUID id, UUID userId, PaymentPurpose purpose, UUID planOrderId,
                                   UUID hireRequestId, long amountPaise, long refundedPaise, PaymentStatus status,
                                   String razorpayOrderId, String razorpayPaymentId, String failureReason,
                                   Instant createdAt) {
    }

    public record RefundView(UUID id, UUID paymentId, long amountPaise, RefundStatus status, String reason,
                             String razorpayRefundId, int attempts, String lastError, Instant createdAt) {
    }

    public record AdminPaymentDetail(AdminPaymentView payment, List<RefundView> refunds) {
    }

    public record PayoutView(UUID id, UUID hireRequestId, UUID influencerId, String influencerName,
                             long amountPaise, String upiId, PayoutStatus status, String upiReference,
                             Instant paidAt, Instant createdAt) {
    }

    public record WebhookView(UUID id, String eventId, String type, Instant processedAt, String error,
                              Instant createdAt) {
    }

    public record CloseOrderRequest(@Min(0) Long amountPaise, @NotBlank @Size(max = 250) String reason) {
    }
}