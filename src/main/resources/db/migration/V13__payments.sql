CREATE TABLE payments
(
    id                  UUID PRIMARY KEY,
    user_id             UUID        NOT NULL REFERENCES users (id),
    purpose             VARCHAR(20) NOT NULL,
    plan_order_id       UUID REFERENCES plan_orders (id),
    hire_request_id     UUID REFERENCES hire_requests (id),
    amount_paise        BIGINT      NOT NULL,
    currency            VARCHAR(3)  NOT NULL DEFAULT 'INR',
    razorpay_order_id   VARCHAR(40) NOT NULL UNIQUE,
    razorpay_payment_id VARCHAR(40) UNIQUE,
    status              VARCHAR(20) NOT NULL DEFAULT 'CREATED',
    refunded_paise      BIGINT      NOT NULL DEFAULT 0,
    failure_reason      VARCHAR(500),
    captured_at         TIMESTAMPTZ,
    version             BIGINT      NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_payment_amount CHECK (amount_paise > 0),
    CONSTRAINT chk_payment_target CHECK (
        (purpose = 'PLAN' AND plan_order_id IS NOT NULL AND hire_request_id IS NULL)
            OR (purpose = 'EXTRA_FEE' AND hire_request_id IS NOT NULL AND plan_order_id IS NULL))
);
-- ek target par ek hi khula payment (FAILED bhi khula hai: late success aa sakta hai)
CREATE UNIQUE INDEX uq_payment_open_plan ON payments (plan_order_id) WHERE status IN ('CREATED', 'FAILED');
CREATE UNIQUE INDEX uq_payment_open_hire ON payments (hire_request_id) WHERE status IN ('CREATED', 'FAILED');
CREATE INDEX idx_payments_user ON payments (user_id, created_at);
CREATE INDEX idx_payments_status ON payments (status, created_at);

CREATE TABLE refunds
(
    id                  UUID PRIMARY KEY,
    payment_id          UUID         NOT NULL REFERENCES payments (id),
    razorpay_payment_id VARCHAR(40)  NOT NULL,
    amount_paise        BIGINT       NOT NULL,
    razorpay_refund_id  VARCHAR(40) UNIQUE,
    status              VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    reason              VARCHAR(300) NOT NULL,
    initiated_by        UUID         REFERENCES users (id) ON DELETE SET NULL,
    dedupe_key          VARCHAR(100) NOT NULL UNIQUE,
    attempts            INTEGER      NOT NULL DEFAULT 0,
    last_error          VARCHAR(500),
    version             BIGINT       NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_refund_amount CHECK (amount_paise > 0)
);
CREATE INDEX idx_refunds_payment ON refunds (payment_id);
CREATE INDEX idx_refunds_status ON refunds (status, created_at);

CREATE TABLE webhook_events
(
    id           UUID PRIMARY KEY,
    event_id     VARCHAR(100) NOT NULL UNIQUE,
    type         VARCHAR(60)  NOT NULL,
    payload      TEXT         NOT NULL,
    processed_at TIMESTAMPTZ,
    error        VARCHAR(500),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE payouts
(
    id              UUID PRIMARY KEY,
    hire_request_id UUID        NOT NULL UNIQUE REFERENCES hire_requests (id),
    influencer_id   UUID        NOT NULL REFERENCES influencer_profiles (id),
    amount_paise    BIGINT      NOT NULL,
    upi_id          VARCHAR(100),
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    upi_reference   VARCHAR(50) UNIQUE,
    paid_by         UUID        REFERENCES users (id) ON DELETE SET NULL,
    paid_at         TIMESTAMPTZ,
    version         BIGINT      NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_payouts_status ON payouts (status, created_at);
CREATE INDEX idx_payouts_influencer ON payouts (influencer_id);

-- invoice number bina gap ke: har financial year ka apna counter
CREATE TABLE invoice_counters
(
    fin_year    VARCHAR(5) PRIMARY KEY,
    last_number INTEGER NOT NULL
);

CREATE TABLE invoices
(
    id             UUID PRIMARY KEY,
    payment_id     UUID         NOT NULL UNIQUE REFERENCES payments (id),
    invoice_number VARCHAR(16)  NOT NULL UNIQUE,
    description    VARCHAR(200) NOT NULL,
    buyer_name     VARCHAR(200) NOT NULL,
    buyer_address  VARCHAR(500),
    buyer_state    VARCHAR(100),
    buyer_gstin    VARCHAR(20),
    base_paise     BIGINT       NOT NULL,
    gst_paise      BIGINT       NOT NULL,
    total_paise    BIGINT       NOT NULL,
    file_key       VARCHAR(255),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);