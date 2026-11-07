ALTER TABLE users
    ADD COLUMN signup_client    VARCHAR(16),
    ADD COLUMN last_seen_at     TIMESTAMPTZ,
    ADD COLUMN last_seen_client VARCHAR(16);
