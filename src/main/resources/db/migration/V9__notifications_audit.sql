CREATE TABLE notifications
(
    id         UUID PRIMARY KEY,
    user_id    UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type       VARCHAR(50)  NOT NULL,
    message    VARCHAR(500) NOT NULL,
    link       VARCHAR(255),
    read_at    TIMESTAMPTZ,
    dedupe_key VARCHAR(150),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_notifications_dedupe UNIQUE (dedupe_key)
);
CREATE INDEX idx_notifications_user ON notifications (user_id, read_at, created_at DESC);

CREATE TABLE audit_logs
(
    id          UUID PRIMARY KEY,
    admin_id    UUID         REFERENCES users (id) ON DELETE SET NULL,
    action      VARCHAR(100) NOT NULL,
    entity_type VARCHAR(50)  NOT NULL,
    entity_id   UUID,
    old_value   VARCHAR(2000),
    new_value   VARCHAR(2000),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_entity ON audit_logs (entity_type, entity_id, created_at DESC);
CREATE INDEX idx_audit_created ON audit_logs (created_at DESC);