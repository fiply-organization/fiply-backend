ALTER TABLE group_members
    ADD COLUMN share_token VARCHAR(12) NOT NULL DEFAULT upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 12));
