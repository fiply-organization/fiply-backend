ALTER TABLE player_rank_seasons ADD COLUMN elite_points DOUBLE PRECISION;

CREATE TABLE rank_elite_cuts (
    id          BIGINT      GENERATED ALWAYS AS IDENTITY,
    user_id     UUID        NOT NULL,
    sport       VARCHAR(16) NOT NULL,
    season_key  VARCHAR(16) NOT NULL,
    elite       BOOLEAN     NOT NULL,
    decided_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_rank_elite_cuts PRIMARY KEY (id)
);

CREATE INDEX idx_rank_elite_cuts_player ON rank_elite_cuts (user_id, sport, season_key, decided_at);
