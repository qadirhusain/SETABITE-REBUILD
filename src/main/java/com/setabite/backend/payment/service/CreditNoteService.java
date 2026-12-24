package com.setabite.backend.payment.service;

import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.payment.entity.CreditNote;
import com.setabite.backend.payment.entity.Refund;
import com.setabite.backend.payment.event.RefundProcessedEvent;
import com.setabite.backend.payment.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CreditNoteService {

    private final CreditNoteRepository notes;
    private final RefundRepository refunds;
    private final PaymentRepository payments;
    private final InvoiceRepository invoices;
    private final JdbcTemplate jdbc;

    @EventListener
    public void onRefund(RefundProcessedEvent event) {
        Refund r = refunds.findById(event.refundId()).orElseThrow();
        boolean ownMoney = payments.findById(r.getPaymentId())
                .map(p -> r.getRazorpayPaymentId().equals(p.getRazorpayPaymentId())).orElse(false);
        // invoice hi nahi tha (duplicate / auto refund) toh credit note bhi nahi
        if (!ownMoney || invoices.findByPaymentId(r.getPaymentId()).isEmpty() || notes.existsByRefundId(r.getId())) {
            return;
        }
        long total = r.getAmountPaise();
        long base = (total * 100 + 59) / 118;
        CreditNote n = new CreditNote();
        n.setRefundId(r.getId());
        n.setPaymentId(r.getPaymentId());
        n.setNumber(nextNumber());
        n.setBasePaise(base);
        n.setGstPaise(total - base);
        n.setTotalPaise(total);
        notes.save(n);
    }

    @Transactional(readOnly = true)
    public List<CreditNote> forShop(UUID userId, UUID paymentId) {
        payments.findById(paymentId).filter(p -> p.getUserId().equals(userId)).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "Payment nahi mila"));
        return notes.findByPaymentIdOrderByCreatedAtAsc(paymentId);
    }

    private String nextNumber() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        int start = today.getMonthValue() >= 4 ? today.getYear() : today.getYear() - 1;
        int a = start % 100;
        int b = (start + 1) % 100;
        Integer n = jdbc.queryForObject("insert into invoice_counters (fin_year, last_number) values (?, 1) "
                + "on conflict (fin_year) do update set last_number = invoice_counters.last_number + 1 "
                + "returning last_number", Integer.class, "C%02d%02d".formatted(a, b));
        return "CN/%02d-%02d/%06d".formatted(a, b, n);
    }
}