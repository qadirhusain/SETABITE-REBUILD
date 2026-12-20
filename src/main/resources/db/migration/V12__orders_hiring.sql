CREATE TABLE plan_orders
(
    id                  UUID PRIMARY KEY,
    shop_id             UUID        NOT NULL REFERENCES shop_profiles (id),
    plan_id             UUID        NOT NULL REFERENCES plans (id),
    plan_name           VARCHAR(50) NOT NULL,
    price_paise         BIGINT      NOT NULL,
    video_count         INTEGER     NOT NULL,
    views_per_video     INTEGER     NOT NULL,
    website_included    BOOLEAN     NOT NULL,
    validity_days       INTEGER     NOT NULL,
    per_video_cap_paise BIGINT      NOT NULL,
    max_per_influencer  INTEGER     NOT NULL,
    status              VARCHAR(20) NOT NULL DEFAULT 'PENDING_PAYMENT',
    starts_at           TIMESTAMPTZ,
    expires_at          TIMESTAMPTZ,
    version             BIGINT      NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_plan_orders_shop ON plan_orders (shop_id, status, expires_at);
CREATE INDEX idx_plan_orders_status_expiry ON plan_orders (status, expires_at);
CREATE UNIQUE INDEX uq_plan_orders_pending ON plan_orders (shop_id, plan_id) WHERE status = 'PENDING_PAYMENT';

CREATE TABLE hire_requests
(
    id                 UUID PRIMARY KEY,
    order_id           UUID        NOT NULL REFERENCES plan_orders (id),
    influencer_id      UUID        NOT NULL REFERENCES influencer_profiles (id),
    video_count        INTEGER     NOT NULL,
    rate_paise         BIGINT      NOT NULL,
    extra_paise        BIGINT      NOT NULL DEFAULT 0,
    travel_paise       BIGINT,
    other_city         BOOLEAN     NOT NULL DEFAULT FALSE,
    brief              VARCHAR(1000),
    status             VARCHAR(20) NOT NULL DEFAULT 'REQUESTED',
    respond_by         TIMESTAMPTZ,
    pay_by             TIMESTAMPTZ,
    accepted_at        TIMESTAMPTZ,
    completed_at       TIMESTAMPTZ,
    dispute_note       VARCHAR(500),
    cancelled_by       UUID        REFERENCES users (id) ON DELETE SET NULL,
    cancel_reason      VARCHAR(300),
    reassigned_from_id UUID REFERENCES hire_requests (id),
    version            BIGINT      NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_hire_video_count CHECK (video_count >= 1)
);
CREATE UNIQUE INDEX uq_hire_open_per_influencer ON hire_requests (order_id, influencer_id) WHERE status IN ('REQUESTED', 'AWAITING_PAYMENT', 'ACCEPTED', 'DISPUTED');
CREATE INDEX idx_hire_order ON hire_requests (order_id, status);
CREATE INDEX idx_hire_influencer ON hire_requests (influencer_id, status);
CREATE INDEX idx_hire_respond_by ON hire_requests (status, respond_by);
CREATE INDEX idx_hire_pay_by ON hire_requests (status, pay_by);

CREATE TABLE hire_videos
(
    id                UUID PRIMARY KEY,
    hire_request_id   UUID        NOT NULL REFERENCES hire_requests (id) ON DELETE CASCADE,
    status            VARCHAR(20) NOT NULL DEFAULT 'SHOOT_PENDING',
    raw_url           VARCHAR(500),
    preview_url       VARCHAR(500),
    issue_note        VARCHAR(500),
    ready_at          TIMESTAMPTZ,
    approve_by        TIMESTAMPTZ,
    approved_at       TIMESTAMPTZ,
    reel_url          VARCHAR(300),
    posted_at         TIMESTAMPTZ,
    ads_status        VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    views_delivered   BIGINT      NOT NULL DEFAULT 0,
    status_changed_by UUID        REFERENCES users (id) ON DELETE SET NULL,
    status_changed_at TIMESTAMPTZ,
    version           BIGINT      NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_hire_videos_request ON hire_videos (hire_request_id);
CREATE INDEX idx_hire_videos_review ON hire_videos (status, approve_by);

CREATE TABLE order_services
(
    id            UUID PRIMARY KEY,
    order_id      UUID        NOT NULL REFERENCES plan_orders (id) ON DELETE CASCADE,
    type          VARCHAR(20) NOT NULL,
    status        VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    details       TEXT,
    logo_file_key VARCHAR(255),
    due_at        TIMESTAMPTZ,
    delivered_url VARCHAR(500),
    version       BIGINT      NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_order_service_type UNIQUE (order_id, type)
);