CREATE TABLE shop_profiles
(
    id                UUID PRIMARY KEY,
    user_id           UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    shop_name         VARCHAR(120),
    owner_name        VARCHAR(100),
    category          VARCHAR(60),
    address           VARCHAR(300),
    state             VARCHAR(100),
    city              VARCHAR(100),
    pincode           VARCHAR(6),
    gstin             VARCHAR(15),
    google_maps_url   VARCHAR(300),
    status            VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    review_note       VARCHAR(500),
    submitted_at      TIMESTAMPTZ,
    reviewed_by       UUID        REFERENCES users (id) ON DELETE SET NULL,
    reviewed_at       TIMESTAMPTZ,
    first_verified_at TIMESTAMPTZ,
    rank_score        INTEGER     NOT NULL DEFAULT 0,
    version           BIGINT      NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_shop_user UNIQUE (user_id)
);
CREATE INDEX idx_shop_status ON shop_profiles (status, submitted_at);
CREATE INDEX idx_shop_location ON shop_profiles (state, city, status);
CREATE INDEX idx_shop_gstin ON shop_profiles (gstin) WHERE gstin IS NOT NULL;

CREATE TABLE shop_documents
(
    id              UUID PRIMARY KEY,
    shop_id         UUID         NOT NULL REFERENCES shop_profiles (id) ON DELETE CASCADE,
    type            VARCHAR(30)  NOT NULL,
    document_number VARCHAR(30),
    file_key        VARCHAR(255) NOT NULL,
    content_type    VARCHAR(50)  NOT NULL,
    size_bytes      BIGINT       NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_shop_document_type UNIQUE (shop_id, type)
);
CREATE INDEX idx_shop_document_number ON shop_documents (type, document_number) WHERE document_number IS NOT NULL;

CREATE TABLE shop_photos
(
    id           UUID PRIMARY KEY,
    shop_id      UUID         NOT NULL REFERENCES shop_profiles (id) ON DELETE CASCADE,
    file_key     VARCHAR(255) NOT NULL,
    thumb_key    VARCHAR(255) NOT NULL,
    content_type VARCHAR(50)  NOT NULL,
    slot         VARCHAR(20)  NOT NULL,
    is_board     BOOLEAN      NOT NULL DEFAULT FALSE,
    sort_order   INTEGER      NOT NULL DEFAULT 0,
    content_hash VARCHAR(64)  NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_shop_photo_hash UNIQUE (shop_id, content_hash)
);
CREATE INDEX idx_shop_photos_shop ON shop_photos (shop_id, sort_order);
CREATE UNIQUE INDEX uq_shop_board_photo ON shop_photos (shop_id) WHERE is_board;

CREATE TABLE shop_review_history
(
    id          UUID PRIMARY KEY,
    shop_id     UUID        NOT NULL REFERENCES shop_profiles (id) ON DELETE CASCADE,
    admin_id    UUID        REFERENCES users (id) ON DELETE SET NULL,
    from_status VARCHAR(30),
    to_status   VARCHAR(30) NOT NULL,
    note        VARCHAR(500),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_shop_history_shop ON shop_review_history (shop_id, created_at);