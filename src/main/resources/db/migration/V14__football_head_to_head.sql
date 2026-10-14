CREATE TABLE head_to_head_pairs (
    id                BIGINT GENERATED ALWAYS AS IDENTITY,
    team_low_api_id   BIGINT      NOT NULL,
    team_high_api_id  BIGINT      NOT NULL,
    synced_at         TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_head_to_head_pairs PRIMARY KEY (id),
    CONSTRAINT uq_head_to_head_pairs UNIQUE (team_low_api_id, team_high_api_id),
    CONSTRAINT ck_head_to_head_pairs_order CHECK (team_low_api_id < team_high_api_id)
);

CREATE TABLE head_to_head_matches (
    id                BIGINT GENERATED ALWAYS AS IDENTITY,
    pair_id           BIGINT       NOT NULL,
    fixture_api_id    BIGINT       NOT NULL,
    kickoff_at        TIMESTAMPTZ  NOT NULL,
    league_api_id     BIGINT       NOT NULL,
    league_name       VARCHAR(120) NOT NULL,
    home_team_api_id  BIGINT       NOT NULL,
    away_team_api_id  BIGINT       NOT NULL,
    goals_home        INTEGER,
    goals_away        INTEGER,
    CONSTRAINT pk_head_to_head_matches PRIMARY KEY (id),
    CONSTRAINT fk_head_to_head_matches_pair FOREIGN KEY (pair_id) REFERENCES head_to_head_pairs (id),
    CONSTRAINT uq_head_to_head_matches_fixture UNIQUE (fixture_api_id)
);

CREATE INDEX idx_head_to_head_matches_pair ON head_to_head_matches (pair_id, kickoff_at DESC);
