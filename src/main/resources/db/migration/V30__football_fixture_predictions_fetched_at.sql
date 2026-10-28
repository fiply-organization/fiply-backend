ALTER TABLE fixture_predictions ADD COLUMN fetched_at TIMESTAMPTZ NOT NULL DEFAULT now();

UPDATE fixture_predictions SET fetched_at = updated_at;
