ALTER TABLE users
    ADD COLUMN state VARCHAR(100);
ALTER TABLE users
    ADD COLUMN terms_accepted_at TIMESTAMPTZ;
ALTER TABLE users
    ADD COLUMN adult_confirmed_at TIMESTAMPTZ;
ALTER TABLE users
    ADD COLUMN deletion_requested_at TIMESTAMPTZ;

CREATE TABLE cities
(
    id         UUID PRIMARY KEY,
    state      VARCHAR(100) NOT NULL,
    name       VARCHAR(100) NOT NULL,
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_cities_state_name ON cities (lower(state), lower(name));

INSERT INTO cities (id, state, name)
SELECT gen_random_uuid(), s.state, unnest(s.cities)
FROM (VALUES ('Andhra Pradesh', ARRAY['Visakhapatnam', 'Vijayawada', 'Guntur', 'Tirupati']),
             ('Arunachal Pradesh', ARRAY['Itanagar']),
             ('Assam', ARRAY['Guwahati', 'Dibrugarh', 'Silchar']),
             ('Bihar', ARRAY['Patna', 'Gaya', 'Muzaffarpur', 'Bhagalpur']),
             ('Chandigarh', ARRAY['Chandigarh']),
             ('Chhattisgarh', ARRAY['Raipur', 'Bhilai', 'Bilaspur']),
             ('Delhi', ARRAY['Delhi', 'New Delhi']),
             ('Goa', ARRAY['Panaji', 'Margao']),
             ('Gujarat', ARRAY['Ahmedabad', 'Surat', 'Vadodara', 'Rajkot']),
             ('Haryana', ARRAY['Gurugram', 'Faridabad', 'Panipat', 'Ambala']),
             ('Himachal Pradesh', ARRAY['Shimla', 'Dharamshala', 'Solan']),
             ('Jammu and Kashmir', ARRAY['Srinagar', 'Jammu']),
             ('Jharkhand', ARRAY['Ranchi', 'Jamshedpur', 'Dhanbad']),
             ('Karnataka', ARRAY['Bengaluru', 'Mysuru', 'Mangaluru', 'Hubballi']),
             ('Kerala', ARRAY['Kochi', 'Thiruvananthapuram', 'Kozhikode']),
             ('Ladakh', ARRAY['Leh']),
             ('Madhya Pradesh', ARRAY['Bhopal', 'Indore', 'Gwalior', 'Jabalpur']),
             ('Maharashtra', ARRAY['Mumbai', 'Pune', 'Nagpur', 'Nashik', 'Thane']),
             ('Manipur', ARRAY['Imphal']),
             ('Meghalaya', ARRAY['Shillong']),
             ('Mizoram', ARRAY['Aizawl']),
             ('Nagaland', ARRAY['Kohima', 'Dimapur']),
             ('Odisha', ARRAY['Bhubaneswar', 'Cuttack', 'Rourkela']),
             ('Puducherry', ARRAY['Puducherry']),
             ('Punjab', ARRAY['Ludhiana', 'Amritsar', 'Jalandhar', 'Patiala']),
             ('Rajasthan', ARRAY['Jaipur', 'Jodhpur', 'Udaipur', 'Kota']),
             ('Sikkim', ARRAY['Gangtok']),
             ('Tamil Nadu', ARRAY['Chennai', 'Coimbatore', 'Madurai', 'Tiruchirappalli']),
             ('Telangana', ARRAY['Hyderabad', 'Warangal']),
             ('Tripura', ARRAY['Agartala']),
             ('Uttar Pradesh', ARRAY['Lucknow', 'Kanpur', 'Varanasi', 'Agra', 'Prayagraj', 'Meerut', 'Ghaziabad',
              'Noida',
              'Bareilly', 'Aligarh', 'Moradabad', 'Gorakhpur', 'Saharanpur', 'Jhansi', 'Mathura', 'Firozabad',
              'Shahjahanpur',
              'Rampur', 'Sitapur', 'Hardoi', 'Lakhimpur Kheri', 'Pilibhit', 'Budaun', 'Etawah', 'Mainpuri', 'Ayodhya',
              'Muzaffarnagar', 'Raebareli', 'Unnao', 'Farrukhabad']),
             ('Uttarakhand', ARRAY['Dehradun', 'Haridwar', 'Haldwani']),
             ('West Bengal', ARRAY['Kolkata', 'Howrah', 'Durgapur', 'Siliguri'])) AS s(state, cities);

CREATE TABLE influencer_profiles
(
    id                     UUID PRIMARY KEY,
    user_id                UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    state                  VARCHAR(100),
    city                   VARCHAR(100),
    niche                  VARCHAR(50),
    languages              VARCHAR(100),
    bio                    VARCHAR(500),
    fee_per_video_paise    BIGINT,
    upi_id                 VARCHAR(100),
    photo_key              VARCHAR(255),
    photo_content_type     VARCHAR(50),
    photo_updated_at       TIMESTAMPTZ,
    instagram_username     VARCHAR(30),
    verify_code            VARCHAR(20),
    verify_code_expires_at TIMESTAMPTZ,
    instagram_verified_at  TIMESTAMPTZ,
    followers_count        BIGINT,
    followers_checked_at   TIMESTAMPTZ,
    status                 VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    review_note            VARCHAR(500),
    submitted_at           TIMESTAMPTZ,
    reviewed_by            UUID        REFERENCES users (id) ON DELETE SET NULL,
    reviewed_at            TIMESTAMPTZ,
    first_verified_at      TIMESTAMPTZ,
    rank_score             INTEGER     NOT NULL DEFAULT 0,
    is_admin_pick          BOOLEAN     NOT NULL DEFAULT FALSE,
    version                BIGINT      NOT NULL DEFAULT 0,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_influencer_user UNIQUE (user_id)
);
CREATE INDEX idx_influencer_listing ON influencer_profiles (state, city, status, rank_score);
-- Instagram username sirf VERIFIED logon mein unique
CREATE UNIQUE INDEX uq_influencer_instagram_verified
    ON influencer_profiles (instagram_username) WHERE status = 'VERIFIED';

CREATE TABLE influencer_reels
(
    id            UUID PRIMARY KEY,
    influencer_id UUID         NOT NULL REFERENCES influencer_profiles (id) ON DELETE CASCADE,
    url           VARCHAR(300) NOT NULL,
    sort_order    INTEGER      NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_reel_per_influencer UNIQUE (influencer_id, url)
);

CREATE TABLE influencer_review_history
(
    id            UUID PRIMARY KEY,
    influencer_id UUID        NOT NULL REFERENCES influencer_profiles (id) ON DELETE CASCADE,
    admin_id      UUID        REFERENCES users (id) ON DELETE SET NULL,
    from_status   VARCHAR(30),
    to_status     VARCHAR(30) NOT NULL,
    note          VARCHAR(500),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_review_history_influencer ON influencer_review_history (influencer_id, created_at);