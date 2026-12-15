ALTER TABLE email_otps
    ADD COLUMN purpose VARCHAR(30) NOT NULL DEFAULT 'EMAIL_VERIFICATION';
ALTER TABLE email_otps
    ALTER COLUMN purpose DROP DEFAULT;

ALTER TABLE email_otps DROP CONSTRAINT uq_email_otps_user;
ALTER TABLE email_otps
    ADD CONSTRAINT uq_email_otps_user_purpose UNIQUE (user_id, purpose);