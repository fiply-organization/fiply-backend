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
    id                         BIGINT GENERATED ALWAYS AS IDENTITY,
    league_id                  BIGINT  NOT NULL,
    year                       INTEGER NOT NULL,
    start_date                 DATE,
    end_date                   DATE,
    current                    BOOLEAN NOT NULL DEFAULT FALSE,
    covers_lineups             BOOLEAN NOT NULL DEFAULT TRUE,
    covers_fixture_statistics  BOOLEAN NOT NULL DEFAULT TRUE,
    covers_players             BOOLEAN NOT NULL DEFAULT TRUE,
    covers_standings           BOOLEAN NOT NULL DEFAULT TRUE,
    covers_predictions         BOOLEAN NOT NULL DEFAULT TRUE,
    history_synced_at          TIMESTAMPTZ,
    clean_sheets_counted_at    TIMESTAMPTZ,
    CONSTRAINT pk_seasons PRIMARY KEY (id),
    CONSTRAINT fk_seasons_league FOREIGN KEY (league_id) REFERENCES leagues (id),
    CONSTRAINT uq_seasons_league_year UNIQUE (league_id, year)
);

CREATE INDEX idx_seasons_league ON seasons (league_id);

CREATE TABLE teams (
    id      BIGINT GENERATED ALWAYS AS IDENTITY,
    api_id  BIGINT       NOT NULL,
    name    VARCHAR(120) NOT NULL,
    search_name VARCHAR(120) GENERATED ALWAYS AS (translate(lower(name), 'áàâäãåāăąćĉčċçďđðéèêëēĕėęěğĝġģĥħíìîïĩīĭįıĵķĺļľŀłńňñņóòôöõøōŏőŕřŗśšşșŝťţțŧúùûüũūŭůűųýÿŷźżž', 'aaaaaaaaacccccdddeeeeeeeeegggghhiiiiiiiiijklllllnnnnooooooooorrrsssssttttuuuuuuuuuuyyyzzz')) STORED,
    code    VARCHAR(10),
    logo    VARCHAR(512),
    national BOOLEAN,
    CONSTRAINT pk_teams PRIMARY KEY (id),
    CONSTRAINT uq_teams_api_id UNIQUE (api_id)
);

CREATE TABLE players (
    id            BIGINT GENERATED ALWAYS AS IDENTITY,
    api_id        BIGINT       NOT NULL,
    name          VARCHAR(120) NOT NULL,
    search_name   VARCHAR(120) GENERATED ALWAYS AS (translate(lower(name), 'áàâäãåāăąćĉčċçďđðéèêëēĕėęěğĝġģĥħíìîïĩīĭįıĵķĺļľŀłńňñņóòôöõøōŏőŕřŗśšşșŝťţțŧúùûüũūŭůűųýÿŷźżž', 'aaaaaaaaacccccdddeeeeeeeeegggghhiiiiiiiiijklllllnnnnooooooooorrrsssssttttuuuuuuuuuuyyyzzz')) STORED,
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
    version                BIGINT      NOT NULL DEFAULT 0,
    api_id                 BIGINT      NOT NULL,
    season_id              BIGINT      NOT NULL,
    home_team_id           BIGINT      NOT NULL,
    away_team_id           BIGINT      NOT NULL,
    kickoff_at             TIMESTAMPTZ NOT NULL,
    round                  VARCHAR(60),
    api_status             VARCHAR(8)  NOT NULL,
    status                 VARCHAR(16) NOT NULL,
    elapsed                INTEGER,
    elapsed_extra          INTEGER,
    goals_home             INTEGER,
    goals_away             INTEGER,
    fulltime_home          INTEGER,
    fulltime_away          INTEGER,
    penalty_home           INTEGER,
    penalty_away           INTEGER,
    winner_side            VARCHAR(4),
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
CREATE INDEX idx_fixtures_kickoff ON fixtures (kickoff_at);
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
    comments              VARCHAR(200),
    CONSTRAINT pk_fixture_events PRIMARY KEY (id),
    CONSTRAINT fk_fixture_events_fixture FOREIGN KEY (fixture_id) REFERENCES fixtures (id)
);

CREATE INDEX idx_fixture_events_fixture ON fixture_events (fixture_id);
CREATE INDEX idx_fixture_events_player ON fixture_events (player_api_id);
CREATE INDEX idx_fixture_events_assist ON fixture_events (assist_player_api_id);

CREATE TABLE season_team_results (
    id           BIGINT GENERATED ALWAYS AS IDENTITY,
    season_id    BIGINT      NOT NULL,
    team_api_id  BIGINT      NOT NULL,
    stage        VARCHAR(24) NOT NULL,
    stage_label  VARCHAR(80),
    final_place  INTEGER,
    CONSTRAINT pk_season_team_results PRIMARY KEY (id),
    CONSTRAINT fk_season_team_results_season FOREIGN KEY (season_id) REFERENCES seasons (id),
    CONSTRAINT uq_season_team_results UNIQUE (season_id, team_api_id)
);

CREATE TABLE clean_sheet_backlog (
    id                BIGINT GENERATED ALWAYS AS IDENTITY,
    season_id         BIGINT      NOT NULL,
    fixture_api_id    BIGINT      NOT NULL,
    home_team_api_id  BIGINT      NOT NULL,
    away_team_api_id  BIGINT      NOT NULL,
    home_goals        INTEGER     NOT NULL,
    away_goals        INTEGER     NOT NULL,
    attempts          INTEGER     NOT NULL DEFAULT 0,
    skipped           BOOLEAN     NOT NULL DEFAULT FALSE,
    counted_at        TIMESTAMPTZ,
    CONSTRAINT pk_clean_sheet_backlog PRIMARY KEY (id),
    CONSTRAINT fk_clean_sheet_backlog_season FOREIGN KEY (season_id) REFERENCES seasons (id),
    CONSTRAINT uq_clean_sheet_backlog UNIQUE (season_id, fixture_api_id)
);

CREATE INDEX idx_clean_sheet_backlog_pending ON clean_sheet_backlog (id) WHERE counted_at IS NULL;

CREATE TABLE standings (
    id             BIGINT GENERATED ALWAYS AS IDENTITY,
    season_id      BIGINT      NOT NULL,
    team_id        BIGINT      NOT NULL,
    rank           INTEGER     NOT NULL,
    group_label    VARCHAR(60),
    played         INTEGER     NOT NULL,
    win            INTEGER     NOT NULL,
    draw           INTEGER     NOT NULL,
    lose           INTEGER     NOT NULL,
    goals_for      INTEGER     NOT NULL,
    goals_against  INTEGER     NOT NULL,
    goals_diff     INTEGER     NOT NULL,
    points         INTEGER     NOT NULL,
    form           VARCHAR(20),
    zone           VARCHAR(24) NOT NULL,
    description    VARCHAR(160),
    updated_at     TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_standings PRIMARY KEY (id),
    CONSTRAINT fk_standings_season FOREIGN KEY (season_id) REFERENCES seasons (id),
    CONSTRAINT fk_standings_team FOREIGN KEY (team_id) REFERENCES teams (id),
    CONSTRAINT uq_standings_season_team UNIQUE (season_id, team_id)
);

CREATE INDEX idx_standings_season_rank ON standings (season_id, rank);
CREATE INDEX idx_standings_team ON standings (team_id);

CREATE TABLE player_statistics (
    id              BIGINT GENERATED ALWAYS AS IDENTITY,
    season_id       BIGINT      NOT NULL,
    team_id         BIGINT      NOT NULL,
    player_id       BIGINT      NOT NULL,
    appearances     INTEGER,
    lineups         INTEGER,
    minutes         INTEGER,
    position        VARCHAR(20),
    goals           INTEGER,
    assists         INTEGER,
    goals_conceded  INTEGER,
    saves           INTEGER,
    clean_sheets    INTEGER     NOT NULL DEFAULT 0,
    yellow_cards    INTEGER,
    red_cards       INTEGER,
    updated_at      TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_player_statistics PRIMARY KEY (id),
    CONSTRAINT fk_player_statistics_season FOREIGN KEY (season_id) REFERENCES seasons (id),
    CONSTRAINT fk_player_statistics_team FOREIGN KEY (team_id) REFERENCES teams (id),
    CONSTRAINT fk_player_statistics_player FOREIGN KEY (player_id) REFERENCES players (id),
    CONSTRAINT uq_player_statistics_season_team_player UNIQUE (season_id, team_id, player_id)
);

CREATE INDEX idx_player_statistics_season_goals ON player_statistics (season_id, goals DESC);
CREATE INDEX idx_player_statistics_season_assists ON player_statistics (season_id, assists DESC);
CREATE INDEX idx_player_statistics_player ON player_statistics (player_id);
CREATE INDEX idx_player_statistics_season_clean_sheets ON player_statistics (season_id, clean_sheets DESC);

CREATE TABLE fixture_lineups (
    id            BIGINT GENERATED ALWAYS AS IDENTITY,
    fixture_id    BIGINT       NOT NULL,
    team_id       BIGINT       NOT NULL,
    formation     VARCHAR(20),
    coach_api_id  BIGINT,
    coach_name    VARCHAR(120),
    coach_photo   VARCHAR(512),
    updated_at    TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_fixture_lineups PRIMARY KEY (id),
    CONSTRAINT fk_fixture_lineups_fixture FOREIGN KEY (fixture_id) REFERENCES fixtures (id),
    CONSTRAINT fk_fixture_lineups_team FOREIGN KEY (team_id) REFERENCES teams (id),
    CONSTRAINT uq_fixture_lineups_fixture_team UNIQUE (fixture_id, team_id)
);

CREATE INDEX idx_fixture_lineups_fixture ON fixture_lineups (fixture_id);
CREATE INDEX idx_fixture_lineups_team ON fixture_lineups (team_id);

CREATE TABLE fixture_lineup_players (
    id             BIGINT GENERATED ALWAYS AS IDENTITY,
    lineup_id      BIGINT       NOT NULL,
    player_api_id  BIGINT       NOT NULL,
    player_name    VARCHAR(120),
    shirt_number   INTEGER,
    position       VARCHAR(8),
    grid           VARCHAR(12),
    starter        BOOLEAN      NOT NULL,
    CONSTRAINT pk_fixture_lineup_players PRIMARY KEY (id),
    CONSTRAINT fk_fixture_lineup_players_lineup FOREIGN KEY (lineup_id) REFERENCES fixture_lineups (id),
    CONSTRAINT uq_fixture_lineup_players UNIQUE (lineup_id, player_api_id)
);

CREATE INDEX idx_fixture_lineup_players_lineup ON fixture_lineup_players (lineup_id);
CREATE INDEX idx_fixture_lineup_players_player ON fixture_lineup_players (player_api_id);

CREATE TABLE fixture_statistics (
    id                BIGINT GENERATED ALWAYS AS IDENTITY,
    fixture_id        BIGINT       NOT NULL,
    team_id           BIGINT       NOT NULL,
    possession        INTEGER,
    expected_goals    NUMERIC(6, 2),
    shots_total       INTEGER,
    shots_on_goal     INTEGER,
    shots_off_goal    INTEGER,
    shots_blocked     INTEGER,
    goalkeeper_saves  INTEGER,
    corner_kicks      INTEGER,
    fouls             INTEGER,
    offsides          INTEGER,
    yellow_cards      INTEGER,
    red_cards         INTEGER,
    passes_total      INTEGER,
    passes_accurate   INTEGER,
    updated_at        TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_fixture_statistics PRIMARY KEY (id),
    CONSTRAINT fk_fixture_statistics_fixture FOREIGN KEY (fixture_id) REFERENCES fixtures (id),
    CONSTRAINT fk_fixture_statistics_team FOREIGN KEY (team_id) REFERENCES teams (id),
    CONSTRAINT uq_fixture_statistics_fixture_team UNIQUE (fixture_id, team_id)
);

CREATE INDEX idx_fixture_statistics_fixture ON fixture_statistics (fixture_id);

CREATE TABLE fixture_predictions (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY,
    fixture_id          BIGINT       NOT NULL,
    winner_team_api_id  BIGINT,
    percent_home        INTEGER,
    percent_draw        INTEGER,
    percent_away        INTEGER,
    advice              VARCHAR(200),
    form_home           INTEGER,
    form_away           INTEGER,
    attack_home         INTEGER,
    attack_away         INTEGER,
    defence_home        INTEGER,
    defence_away        INTEGER,
    poisson_home        INTEGER,
    poisson_away        INTEGER,
    h2h_home            INTEGER,
    h2h_away            INTEGER,
    goals_home          INTEGER,
    goals_away          INTEGER,
    total_home          INTEGER,
    total_away          INTEGER,
    updated_at          TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_fixture_predictions PRIMARY KEY (id),
    CONSTRAINT fk_fixture_predictions_fixture FOREIGN KEY (fixture_id) REFERENCES fixtures (id),
    CONSTRAINT uq_fixture_predictions_fixture UNIQUE (fixture_id)
);
