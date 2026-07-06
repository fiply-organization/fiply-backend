CREATE TABLE leagues (
    id            BIGINT GENERATED ALWAYS AS IDENTITY,
    api_id        BIGINT       NOT NULL,
    name          VARCHAR(120) NOT NULL,
    type          VARCHAR(32)  NOT NULL,
    logo          VARCHAR(512),
    country_name  VARCHAR(80)  NOT NULL,
    country_code  VARCHAR(8),
    country_flag  VARCHAR(512),
    CONSTRAINT pk_leagues PRIMARY KEY (id),
    CONSTRAINT uq_leagues_api_id UNIQUE (api_id)
);

CREATE TABLE seasons (
    id          BIGINT GENERATED ALWAYS AS IDENTITY,
    league_id   BIGINT  NOT NULL,
    year        INTEGER NOT NULL,
    start_date  DATE,
    end_date    DATE,
    current     BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_seasons PRIMARY KEY (id),
    CONSTRAINT fk_seasons_league FOREIGN KEY (league_id) REFERENCES leagues (id),
    CONSTRAINT uq_seasons_league_year UNIQUE (league_id, year)
);

CREATE INDEX idx_seasons_league ON seasons (league_id);

CREATE TABLE teams (
    id      BIGINT GENERATED ALWAYS AS IDENTITY,
    api_id  BIGINT       NOT NULL,
    name    VARCHAR(120) NOT NULL,
    code    VARCHAR(10),
    logo    VARCHAR(512),
    CONSTRAINT pk_teams PRIMARY KEY (id),
    CONSTRAINT uq_teams_api_id UNIQUE (api_id)
);

CREATE TABLE players (
    id            BIGINT GENERATED ALWAYS AS IDENTITY,
    api_id        BIGINT       NOT NULL,
    name          VARCHAR(120) NOT NULL,
    position      VARCHAR(20),
    shirt_number  INTEGER,
    photo         VARCHAR(512),
    team_id       BIGINT,
    CONSTRAINT pk_players PRIMARY KEY (id),
    CONSTRAINT uq_players_api_id UNIQUE (api_id),
    CONSTRAINT fk_players_team FOREIGN KEY (team_id) REFERENCES teams (id)
);

CREATE INDEX idx_players_team ON players (team_id);

CREATE TABLE fixtures (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY,
    api_id                 BIGINT      NOT NULL,
    season_id              BIGINT      NOT NULL,
    home_team_id           BIGINT      NOT NULL,
    away_team_id           BIGINT      NOT NULL,
    kickoff_at             TIMESTAMPTZ NOT NULL,
    round                  VARCHAR(60),
    api_status             VARCHAR(8)  NOT NULL,
    status                 VARCHAR(16) NOT NULL,
    elapsed                INTEGER,
    goals_home             INTEGER,
    goals_away             INTEGER,
    fulltime_home          INTEGER,
    fulltime_away          INTEGER,
    result_signature       VARCHAR(128),
    finished_announced_at  TIMESTAMPTZ,
    created_at             TIMESTAMPTZ NOT NULL,
    updated_at             TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_fixtures PRIMARY KEY (id),
    CONSTRAINT uq_fixtures_api_id UNIQUE (api_id),
    CONSTRAINT fk_fixtures_season FOREIGN KEY (season_id) REFERENCES seasons (id),
    CONSTRAINT fk_fixtures_home_team FOREIGN KEY (home_team_id) REFERENCES teams (id),
    CONSTRAINT fk_fixtures_away_team FOREIGN KEY (away_team_id) REFERENCES teams (id)
);

CREATE INDEX idx_fixtures_season_kickoff ON fixtures (season_id, kickoff_at);
CREATE INDEX idx_fixtures_status ON fixtures (status);
CREATE INDEX idx_fixtures_home_team ON fixtures (home_team_id);
CREATE INDEX idx_fixtures_away_team ON fixtures (away_team_id);

CREATE TABLE fixture_events (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY,
    fixture_id            BIGINT      NOT NULL,
    minute                INTEGER     NOT NULL,
    extra_minute          INTEGER,
    team_api_id           BIGINT      NOT NULL,
    player_api_id         BIGINT,
    player_name           VARCHAR(120),
    assist_player_api_id  BIGINT,
    assist_name           VARCHAR(120),
    type                  VARCHAR(20) NOT NULL,
    detail                VARCHAR(60),
    CONSTRAINT pk_fixture_events PRIMARY KEY (id),
    CONSTRAINT fk_fixture_events_fixture FOREIGN KEY (fixture_id) REFERENCES fixtures (id)
);

CREATE INDEX idx_fixture_events_fixture ON fixture_events (fixture_id);
CREATE INDEX idx_fixture_events_player ON fixture_events (player_api_id);
CREATE INDEX idx_fixture_events_assist ON fixture_events (assist_player_api_id);
