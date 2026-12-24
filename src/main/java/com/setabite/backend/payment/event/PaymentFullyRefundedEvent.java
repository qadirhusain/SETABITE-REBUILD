package com.setabite.backend.payment.event;

import java.util.UUID;

public record PaymentFullyRefundedEvent(UUID paymentId) {}