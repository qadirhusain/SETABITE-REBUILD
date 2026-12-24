package com.setabite.backend.payment.event;

import java.util.UUID;

/** Payment apply ho gaya (plan active / extra paid). Part 3 mein isi par invoice banega. */
public record PaymentCapturedEvent(UUID paymentId) {}