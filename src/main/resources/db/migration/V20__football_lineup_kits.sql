ALTER TABLE fixture_lineups
    ADD COLUMN outfield_shirt_color    VARCHAR(7),
    ADD COLUMN outfield_number_color   VARCHAR(7),
    ADD COLUMN outfield_border_color   VARCHAR(7),
    ADD COLUMN goalkeeper_shirt_color  VARCHAR(7),
    ADD COLUMN goalkeeper_number_color VARCHAR(7),
    ADD COLUMN goalkeeper_border_color VARCHAR(7),
    ADD COLUMN kit_checked_at          TIMESTAMPTZ;

CREATE INDEX idx_fixture_lineups_kit_unchecked ON fixture_lineups (fixture_id) WHERE kit_checked_at IS NULL;
