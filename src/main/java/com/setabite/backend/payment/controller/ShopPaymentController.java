package com.setabite.backend.payment.controller;

import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.payment.dto.PaymentDtos.*;
import com.setabite.backend.payment.entity.CreditNote;
import com.setabite.backend.payment.service.CheckoutService;
import com.setabite.backend.payment.service.CreditNoteService;
import com.setabite.backend.payment.service.InvoiceService;
import com.setabite.backend.payment.service.PaymentSyncService;
import com.setabite.backend.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/shop")
@RequiredArgsConstructor
public class ShopPaymentController {

    private final CheckoutService checkout;
    private final InvoiceService invoices;
    private final PaymentSyncService sync;
    private final CreditNoteService creditNotes;

    @PostMapping("/orders/{id}/pay")
    public CheckoutResponse payPlan(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return checkout.payPlan(user.id(), id);
    }

    @PostMapping("/hire-requests/{id}/pay")
    public CheckoutResponse payExtra(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return checkout.payExtra(user.id(), id);
    }

    @PostMapping("/payments/verify")
    public VerifyResponse verify(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody VerifyRequest req) {
        return checkout.verify(user.id(), req);
    }

    @GetMapping("/payments")
    public PageResponse<PaymentView> history(@AuthenticationPrincipal AuthUser user,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "10") int size) {
        return invoices.history(user.id(), page, size);
    }

    @GetMapping("/payments/{id}/invoice")
    public InvoiceView invoice(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return invoices.forShop(user.id(), id);
    }

    @GetMapping("/payments/{id}/status")
    public VerifyResponse status(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return sync.status(user.id(), id);
    }

    @GetMapping("/payments/{id}/credit-notes")
    public List<CreditNote> creditNotes(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return creditNotes.forShop(user.id(), id);
    }
}