ALTER TABLE player_reports ADD COLUMN resolved_at TIMESTAMPTZ;
ALTER TABLE player_reports ADD COLUMN resolved_by UUID;
ALTER TABLE player_reports ADD COLUMN resolution_note VARCHAR(500);

CREATE INDEX ix_player_reports_open ON player_reports (reported_at DESC, id DESC) WHERE resolved_at IS NULL;
