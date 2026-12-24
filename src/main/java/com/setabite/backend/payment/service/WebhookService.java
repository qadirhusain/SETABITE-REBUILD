package com.setabite.backend.payment.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.common.util.Hashing;
import com.setabite.backend.payment.dto.PaymentDtos;
import com.setabite.backend.payment.entity.WebhookEvent;
import com.setabite.backend.payment.razorpay.RazorpayClient;
import com.setabite.backend.payment.razorpay.RazorpayClient.RzpPayment;
import com.setabite.backend.payment.razorpay.RazorpayClient.RzpRefund;
import com.setabite.backend.payment.repository.RefundRepository;
import com.setabite.backend.payment.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookService {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Body(String event, Payload payload) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Payload(PaymentWrap payment, RefundWrap refund) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RefundWrap(RzpRefund entity) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PaymentWrap(RzpPayment entity) {
    }

    private final RazorpayClient razorpay;
    private final WebhookEventRepository webhookEvents;
    private final RefundRepository refunds;
    private final RefundService refundService;
    private final PaymentCaptureService captureService;
    private final TransactionTemplate tx;
    private final JsonMapper json;

    public void handle(byte[] raw, String signature, String eventId) {
        if (!razorpay.validWebhookSignature(raw, signature)) {
            log.warn("Webhook: galat signature");
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SIGNATURE", "Signature galat hai");
        }
        String text = new String(raw, StandardCharsets.UTF_8);
        Body body = json.readValue(text, Body.class);
        String id = eventId == null || eventId.isBlank() ? Hashing.sha256Hex(text) : eventId;
        String type = body.event() == null ? "unknown" : body.event();

        tx.executeWithoutResult(s -> webhookEvents.insertIfNew(UUID.randomUUID(), id, type, text));
        WebhookEvent saved = webhookEvents.findByEventId(id).orElseThrow();
        if (saved.getProcessedAt() != null) {
            return;
        }
        try {
            process(type, body);
            mark(id, Instant.now(), null);
        } catch (RuntimeException e) {
            log.error("Webhook {} process fail", id, e);
            mark(id, null, String.valueOf(e.getMessage()));
            throw e;                                   // non-2xx: Razorpay dobara bhejega
        }
    }

    private void process(String type, Body body) {
        if (body.payload() == null) {
            return;
        }
        if (type.startsWith("refund.")) {
            RefundWrap wrap = body.payload().refund();
            if (wrap != null && wrap.entity() != null) {
                var ours = refunds.findByRazorpayRefundId(wrap.entity().id());
                if (ours.isPresent()) {
                    refundService.apply(ours.get().getId(), wrap.entity());
                } else if ("refund.processed".equals(type)) {
                    refundService.external(wrap.entity());
                }
            }
            return;
        }
        RzpPayment payment = body.payload().payment() == null ? null : body.payload().payment().entity();
        if (payment == null || payment.orderId() == null) {
            return;
        }
        switch (type) {
            case "payment.captured", "order.paid" -> captureService.capture(payment);
            case "payment.failed" -> captureService.failed(payment);
            case "payment.dispute.created" -> captureService.disputed(payment);
            case "payment.dispute.won" -> captureService.disputeWon(payment);
            default -> log.info("Webhook type ignore: {}", type);
        }
    }

    private void mark(String eventId, Instant processedAt, String error) {
        tx.executeWithoutResult(s -> webhookEvents.findByEventId(eventId).ifPresent(e -> {
            e.setProcessedAt(processedAt);
            e.setError(error != null && error.length() > 500 ? error.substring(0, 500) : error);
            if (error != null) {
                e.setAttempts(e.getAttempts() + 1);
            }
        }));
    }

    public PageResponse<PaymentDtos.WebhookView> list(int page, int size) {
        var result = webhookEvents.findAll(PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100),
                Sort.by("createdAt").descending()));
        return PageResponse.of(result, result.getContent().stream()
                .map(e -> new PaymentDtos.WebhookView(e.getId(), e.getEventId(), e.getType(), e.getProcessedAt(),
                        e.getError(), e.getCreatedAt()))
                .toList());
    }

    public void retry(UUID id) {
        WebhookEvent e = webhookEvents.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "WEBHOOK_NOT_FOUND", "Webhook nahi mila"));
        if (e.getProcessedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_PROCESSED", "Ye pehle hi process ho chuka hai");
        }
        try {
            process(e.getType(), json.readValue(e.getPayload(), Body.class));
            mark(e.getEventId(), Instant.now(), null);
        } catch (RuntimeException ex) {
            mark(e.getEventId(), null, String.valueOf(ex.getMessage()));
            throw ex;
        }
    }
}