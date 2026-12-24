ALTER TABLE payments
    ADD COLUMN last_checked_at TIMESTAMPTZ;
ALTER TABLE payments
    ADD COLUMN disputed_at TIMESTAMPTZ;
ALTER TABLE webhook_events
    ADD COLUMN attempts INTEGER NOT NULL DEFAULT 0;

CREATE TABLE credit_notes
(
    id          UUID PRIMARY KEY,
    refund_id   UUID        NOT NULL UNIQUE REFERENCES refunds (id),
    payment_id  UUID        NOT NULL REFERENCES payments (id),
    number      VARCHAR(16) NOT NULL UNIQUE,
    base_paise  BIGINT      NOT NULL,
    gst_paise   BIGINT      NOT NULL,
    total_paise BIGINT      NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);