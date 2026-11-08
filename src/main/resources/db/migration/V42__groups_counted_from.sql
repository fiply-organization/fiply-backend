ALTER TABLE group_leagues ADD COLUMN counted_from TIMESTAMPTZ;

UPDATE group_leagues gl
SET counted_from = g.created_at
FROM groups g
WHERE g.id = gl.group_id;

ALTER TABLE group_leagues ALTER COLUMN counted_from SET DEFAULT now();
ALTER TABLE group_leagues ALTER COLUMN counted_from SET NOT NULL;
