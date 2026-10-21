CREATE TABLE team_form_syncs (
    id           BIGINT GENERATED ALWAYS AS IDENTITY,
    team_api_id  BIGINT      NOT NULL,
    synced_at    TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_team_form_syncs PRIMARY KEY (id),
    CONSTRAINT uq_team_form_syncs_team UNIQUE (team_api_id)
);

CREATE TABLE team_form_matches (
    id                BIGINT GENERATED ALWAYS AS IDENTITY,
    sync_id           BIGINT       NOT NULL,
    fixture_api_id    BIGINT       NOT NULL,
    kickoff_at        TIMESTAMPTZ  NOT NULL,
    league_api_id     BIGINT       NOT NULL,
    league_name       VARCHAR(120) NOT NULL,
    league_logo       VARCHAR(512),
    home_team_api_id  BIGINT       NOT NULL,
    home_team_name    VARCHAR(120) NOT NULL,
    home_team_logo    VARCHAR(512),
    away_team_api_id  BIGINT       NOT NULL,
    away_team_name    VARCHAR(120) NOT NULL,
    away_team_logo    VARCHAR(512),
    goals_home        INTEGER,
    goals_away        INTEGER,
    CONSTRAINT pk_team_form_matches PRIMARY KEY (id),
    CONSTRAINT fk_team_form_matches_sync FOREIGN KEY (sync_id) REFERENCES team_form_syncs (id),
    CONSTRAINT uq_team_form_matches_fixture UNIQUE (sync_id, fixture_api_id)
);

CREATE INDEX idx_team_form_matches_sync ON team_form_matches (sync_id, kickoff_at DESC);
