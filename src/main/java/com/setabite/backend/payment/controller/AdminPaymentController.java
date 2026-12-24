package com.setabite.backend.payment.controller;

import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.payment.dto.PaymentDtos.*;
import com.setabite.backend.payment.enums.PaymentStatus;
import com.setabite.backend.payment.enums.PayoutStatus;
import com.setabite.backend.payment.enums.RefundStatus;
import com.setabite.backend.payment.service.*;
import com.setabite.backend.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminPaymentController {

    private final AdminPaymentService payments;
    private final RefundService refunds;
    private final PayoutService payouts;
    private final WebhookService webhooks;
    private final OrderCloseService orderClose;

    @GetMapping("/payments")
    public PageResponse<AdminPaymentView> list(@RequestParam(required = false) PaymentStatus status,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        return payments.list(status, page, size);
    }

    @GetMapping("/payments/{id}")
    public AdminPaymentDetail detail(@PathVariable UUID id) {
        return payments.detail(id);
    }

    @PostMapping("/payments/{id}/refund")
    public AdminPaymentDetail refund(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                     @Valid @RequestBody RefundRequest req) {
        return payments.refund(admin.id(), id, req.amountPaise(), req.reason());
    }

    @PostMapping("/payments/{id}/sync")
    public AdminPaymentDetail sync(@PathVariable UUID id) {
        return payments.sync(id);
    }

    @GetMapping("/refunds")
    public PageResponse<RefundView> refundList(@RequestParam(required = false) RefundStatus status,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        return payments.refundList(status, page, size);
    }

    @PostMapping("/refunds/{id}/retry")
    public void retryRefund(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id) {
        refunds.retry(admin.id(), id);
    }

    @GetMapping("/webhooks")
    public PageResponse<WebhookView> webhookList(@RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        return webhooks.list(page, size);
    }

    @PostMapping("/webhooks/{id}/retry")
    public void retryWebhook(@PathVariable UUID id) {
        webhooks.retry(id);
    }

    @GetMapping("/payouts")
    public PageResponse<PayoutView> payoutList(@RequestParam(required = false) PayoutStatus status,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        return payouts.list(status, page, size);
    }

    @PostMapping("/payouts/{id}/mark-paid")
    public PayoutView markPaid(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                               @Valid @RequestBody MarkPaidRequest req) {
        return payouts.markPaid(admin.id(), id, req.upiReference());
    }

    @PostMapping("/payouts/{id}/hold")
    public PayoutView hold(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id) {
        return payouts.setHold(admin.id(), id, true);
    }

    @PostMapping("/payouts/{id}/release")
    public PayoutView release(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id) {
        return payouts.setHold(admin.id(), id, false);
    }

    @PostMapping("/orders/{id}/close")
    public void closeOrder(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                           @Valid @RequestBody CloseOrderRequest req) {
        orderClose.close(admin.id(), id, req.amountPaise(), req.reason());
    }
}