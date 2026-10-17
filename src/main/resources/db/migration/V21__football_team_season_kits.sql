CREATE TABLE team_season_kits (
    id                         BIGINT GENERATED ALWAYS AS IDENTITY,
    team_id                    BIGINT      NOT NULL,
    season_year                INTEGER     NOT NULL,
    kit                        VARCHAR(8)  NOT NULL,
    outfield_primary_color     VARCHAR(6),
    outfield_secondary_color   VARCHAR(6),
    outfield_number_color      VARCHAR(6),
    goalkeeper_primary_color   VARCHAR(6),
    goalkeeper_secondary_color VARCHAR(6),
    goalkeeper_number_color    VARCHAR(6),
    updated_at                 TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_team_season_kits PRIMARY KEY (id),
    CONSTRAINT fk_team_season_kits_team FOREIGN KEY (team_id) REFERENCES teams (id),
    CONSTRAINT uq_team_season_kits UNIQUE (team_id, season_year, kit),
    CONSTRAINT ck_team_season_kits_kit CHECK (kit IN ('HOME', 'AWAY')),
    CONSTRAINT ck_team_season_kits_outfield CHECK (
        (outfield_primary_color IS NULL AND outfield_secondary_color IS NULL AND outfield_number_color IS NULL)
        OR (outfield_primary_color ~ '^[0-9a-f]{6}$' AND outfield_secondary_color ~ '^[0-9a-f]{6}$'
            AND outfield_number_color ~ '^[0-9a-f]{6}$')),
    CONSTRAINT ck_team_season_kits_goalkeeper CHECK (
        (goalkeeper_primary_color IS NULL AND goalkeeper_secondary_color IS NULL AND goalkeeper_number_color IS NULL)
        OR (goalkeeper_primary_color ~ '^[0-9a-f]{6}$' AND goalkeeper_secondary_color ~ '^[0-9a-f]{6}$'
            AND goalkeeper_number_color ~ '^[0-9a-f]{6}$'))
);
