CREATE TABLE plans
(
    id                  UUID PRIMARY KEY,
    name                VARCHAR(50) NOT NULL,
    price_paise         BIGINT      NOT NULL,
    video_count         INTEGER     NOT NULL,
    views_per_video     INTEGER     NOT NULL,
    website_included    BOOLEAN     NOT NULL DEFAULT FALSE,
    validity_days       INTEGER     NOT NULL DEFAULT 30,
    per_video_cap_paise BIGINT      NOT NULL DEFAULT 100000,
    max_per_influencer  INTEGER     NOT NULL DEFAULT 5,
    active              BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_plans_name ON plans (lower(name));

INSERT INTO plans (id, name, price_paise, video_count, views_per_video, website_included)
VALUES (gen_random_uuid(), 'SILVER', 700000, 2, 100000, FALSE),
       (gen_random_uuid(), 'GOLD', 2000000, 6, 100000, FALSE),
       (gen_random_uuid(), 'DIAMOND', 3200000, 10, 100000, TRUE);