package com.setabite.backend.payment.service;

import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.config.AppProperties;
import com.setabite.backend.hiring.repository.PlanOrderRepository;
import com.setabite.backend.payment.dto.PaymentDtos.*;
import com.setabite.backend.payment.entity.Invoice;
import com.setabite.backend.payment.entity.Payment;
import com.setabite.backend.payment.enums.PaymentPurpose;
import com.setabite.backend.payment.event.PaymentCapturedEvent;
import com.setabite.backend.payment.repository.InvoiceRepository;
import com.setabite.backend.payment.repository.PaymentRepository;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class InvoiceService {

    private final InvoiceRepository invoices;
    private final PaymentRepository payments;
    private final PlanOrderRepository orders;
    private final ShopProfileRepository shops;
    private final JdbcTemplate jdbc;
    private final AppProperties props;

    /** Capture wali transaction mein hi chalta hai: rollback hua toh number bhi wapas. */
    @EventListener
    public void onCaptured(PaymentCapturedEvent event) {
        Payment p = payments.findById(event.paymentId()).orElseThrow();
        if (invoices.findByPaymentId(p.getId()).isPresent()) {
            return;
        }
        ShopProfile shop = shops.findByUserId(p.getUserId()).orElseThrow();
        long total = p.getAmountPaise();
        long base = (total * 100 + 59) / 118;                // GST price ke andar, round half up

        Invoice i = new Invoice();
        i.setPaymentId(p.getId());
        i.setInvoiceNumber(nextNumber());
        i.setDescription(p.getPurpose() == PaymentPurpose.PLAN
                ? orders.findById(p.getPlanOrderId()).orElseThrow().getPlanName() + " marketing plan"
                : "Influencer ka extra fee");
        i.setBuyerName(shop.getShopName());
        i.setBuyerAddress(Stream.of(shop.getAddress(), shop.getCity(), shop.getPincode())
                .filter(s -> s != null && !s.isBlank()).collect(Collectors.joining(", ")));
        i.setBuyerState(shop.getState());
        i.setBuyerGstin(shop.getGstin());
        i.setBasePaise(base);
        i.setGstPaise(total - base);
        i.setTotalPaise(total);
        invoices.save(i);
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentView> history(UUID userId, int page, int size) {
        Page<Payment> result = payments.findByUserId(userId, PageRequest.of(Math.max(page, 0),
                Math.clamp(size, 1, 50), Sort.by("createdAt").descending()));
        Map<UUID, String> numbers = invoices
                .findByPaymentIdIn(result.getContent().stream().map(Payment::getId).toList()).stream()
                .collect(Collectors.toMap(Invoice::getPaymentId, Invoice::getInvoiceNumber));
        return PageResponse.of(result, result.getContent().stream()
                .map(p -> new PaymentView(p.getId(), p.getPurpose(), p.getPlanOrderId(), p.getHireRequestId(),
                        p.getAmountPaise(), p.getRefundedPaise(), p.getStatus(), numbers.get(p.getId()),
                        p.getCreatedAt()))
                .toList());
    }

    @Transactional(readOnly = true)
    public InvoiceView forShop(UUID userId, UUID paymentId) {
        payments.findById(paymentId).filter(p -> p.getUserId().equals(userId))
                .orElseThrow(this::notFound);
        Invoice i = invoices.findByPaymentId(paymentId).orElseThrow(this::notFound);
        AppProperties.Invoice seller = props.getInvoice();
        boolean sameState = seller.getSellerState().equalsIgnoreCase(i.getBuyerState());
        long cgst = sameState ? i.getGstPaise() / 2 : 0;
        long sgst = sameState ? i.getGstPaise() - cgst : 0;
        return new InvoiceView(i.getInvoiceNumber(), i.getCreatedAt(), i.getDescription(),
                seller.getSellerName(), seller.getSellerGstin(), seller.getSellerAddress(),
                i.getBuyerName(), i.getBuyerAddress(), i.getBuyerState(), i.getBuyerGstin(),
                i.getBasePaise(), cgst, sgst, sameState ? 0 : i.getGstPaise(), i.getTotalPaise());
    }

    private String nextNumber() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        int start = today.getMonthValue() >= 4 ? today.getYear() : today.getYear() - 1;
        String finYear = "%02d-%02d".formatted(start % 100, (start + 1) % 100);
        Integer n = jdbc.queryForObject("insert into invoice_counters (fin_year, last_number) values (?, 1) "
                + "on conflict (fin_year) do update set last_number = invoice_counters.last_number + 1 "
                + "returning last_number", Integer.class, finYear);
        return "SB/%s/%06d".formatted(finYear, n);
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND", "Invoice nahi mila");
    }
}