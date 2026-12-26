ALTER TABLE users
    ADD COLUMN deleted_at TIMESTAMPTZ;
CREATE INDEX idx_users_deletion_due ON users (deletion_requested_at) WHERE deletion_requested_at IS NOT NULL AND deleted_at IS NULL;

CREATE TABLE contact_messages
(
    id         UUID PRIMARY KEY,
    user_id    UUID          REFERENCES users (id) ON DELETE SET NULL,
    name       VARCHAR(100)  NOT NULL,
    phone      VARCHAR(15)   NOT NULL,
    email      VARCHAR(254),
    city       VARCHAR(100),
    category   VARCHAR(20)   NOT NULL,
    message    VARCHAR(1000) NOT NULL,
    status     VARCHAR(20)   NOT NULL DEFAULT 'NEW',
    admin_note VARCHAR(1000),
    handled_by UUID          REFERENCES users (id) ON DELETE SET NULL,
    handled_at TIMESTAMPTZ,
    version    BIGINT        NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_contact_status ON contact_messages (status, created_at);
CREATE INDEX idx_contact_phone ON contact_messages (phone, created_at);

CREATE INDEX idx_reels_url ON influencer_reels (url);