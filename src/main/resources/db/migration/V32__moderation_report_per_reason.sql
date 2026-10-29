ALTER TABLE player_reports DROP CONSTRAINT uq_player_reports_pair;
ALTER TABLE player_reports ADD CONSTRAINT uq_player_reports_reason UNIQUE (reporter_id, reported_id, reason);
