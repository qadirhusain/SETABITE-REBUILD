package com.setabite.backend.payment.controller;

import com.setabite.backend.payment.service.WebhookService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class RazorpayWebhookController {

    private final WebhookService webhooks;

    @PostMapping("/api/webhooks/razorpay")
    public void receive(@RequestBody byte[] body,
                        @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
                        @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventId) {
        webhooks.handle(body, signature, eventId);
    }
}