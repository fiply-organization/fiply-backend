ALTER TABLE fixture_lineup_players ALTER COLUMN player_api_id DROP NOT NULL;

CREATE TEMP TABLE short_lineup_fixtures ON COMMIT DROP AS
SELECT DISTINCT l.fixture_id
FROM fixture_lineups l
JOIN fixtures f ON f.id = l.fixture_id
WHERE f.status = 'FINISHED'
  AND (SELECT count(*) FROM fixture_lineup_players p WHERE p.lineup_id = l.id AND p.starter) < 11;

DELETE FROM fixture_lineup_players
WHERE lineup_id IN (SELECT id FROM fixture_lineups WHERE fixture_id IN (SELECT fixture_id FROM short_lineup_fixtures));

DELETE FROM fixture_lineups WHERE fixture_id IN (SELECT fixture_id FROM short_lineup_fixtures);

UPDATE fixtures SET details_backfilled_at = NULL WHERE id IN (SELECT fixture_id FROM short_lineup_fixtures);
