ALTER TABLE head_to_head_matches ADD COLUMN league_logo VARCHAR(512);

UPDATE head_to_head_matches m
SET league_logo = l.logo
FROM leagues l
WHERE l.api_id = m.league_api_id;
