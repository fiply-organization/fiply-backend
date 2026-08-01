CREATE TABLE point_rulesets (
    id                     UUID          NOT NULL,
    name                   VARCHAR(80)   NOT NULL,
    is_default             BOOLEAN       NOT NULL DEFAULT FALSE,
    exact_score_points     INTEGER       NOT NULL,
    winner_points          INTEGER       NOT NULL,
    scorer_points          INTEGER       NOT NULL,
    assist_points          INTEGER       NOT NULL,
    cards_points           INTEGER       NOT NULL,
    season_market_points   INTEGER       NOT NULL,
    odd_multiplier         NUMERIC(10,2),
    odds_bookmaker_api_id  BIGINT,
    created_at             TIMESTAMPTZ   NOT NULL,
    CONSTRAINT pk_point_rulesets PRIMARY KEY (id)
);

CREATE UNIQUE INDEX uq_point_rulesets_default ON point_rulesets (is_default) WHERE is_default;

CREATE TABLE groups (
    id          UUID         NOT NULL,
    name        VARCHAR(120) NOT NULL,
    ruleset_id  UUID,
    created_at  TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_groups PRIMARY KEY (id),
    CONSTRAINT fk_groups_ruleset FOREIGN KEY (ruleset_id) REFERENCES point_rulesets (id)
);

CREATE INDEX idx_groups_ruleset ON groups (ruleset_id);

CREATE TABLE group_members (
    id         BIGINT GENERATED ALWAYS AS IDENTITY,
    group_id   UUID        NOT NULL,
    user_id    UUID        NOT NULL,
    role       VARCHAR(16) NOT NULL,
    joined_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_group_members PRIMARY KEY (id),
    CONSTRAINT fk_group_members_group FOREIGN KEY (group_id) REFERENCES groups (id),
    CONSTRAINT uq_group_members_group_user UNIQUE (group_id, user_id)
);

CREATE UNIQUE INDEX uq_group_members_owner ON group_members (group_id) WHERE role = 'OWNER';
CREATE INDEX idx_group_members_group ON group_members (group_id);
CREATE INDEX idx_group_members_user ON group_members (user_id);

CREATE TABLE group_leagues (
    id             BIGINT GENERATED ALWAYS AS IDENTITY,
    group_id       UUID   NOT NULL,
    league_api_id  BIGINT NOT NULL,
    CONSTRAINT pk_group_leagues PRIMARY KEY (id),
    CONSTRAINT fk_group_leagues_group FOREIGN KEY (group_id) REFERENCES groups (id),
    CONSTRAINT uq_group_leagues_group_league UNIQUE (group_id, league_api_id)
);

CREATE INDEX idx_group_leagues_group ON group_leagues (group_id);

CREATE TABLE user_predictions (
    id                       UUID         NOT NULL,
    user_id                  UUID         NOT NULL,
    scope                    VARCHAR(8)   NOT NULL,
    fixture_api_id           BIGINT,
    league_api_id            BIGINT,
    season_year              INTEGER,
    bet_type                 VARCHAR(16),
    market_type              VARCHAR(32),
    predicted_home_goals     INTEGER,
    predicted_away_goals     INTEGER,
    predicted_player_api_id  BIGINT,
    predicted_team_api_id    BIGINT,
    predicted_cards_bucket   VARCHAR(16),
    odd_snapshot             NUMERIC(10,3),
    result                   VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    outcome                  VARCHAR(16),
    global_points            INTEGER      NOT NULL DEFAULT 0,
    created_at               TIMESTAMPTZ  NOT NULL,
    updated_at               TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_user_predictions PRIMARY KEY (id),
    CONSTRAINT ck_user_predictions_scope CHECK (
        (scope = 'MATCH'  AND fixture_api_id IS NOT NULL
                          AND bet_type IS NOT NULL
                          AND league_api_id IS NULL AND season_year IS NULL AND market_type IS NULL) OR
        (scope = 'SEASON' AND fixture_api_id IS NULL AND bet_type IS NULL
                          AND league_api_id IS NOT NULL AND season_year IS NOT NULL
                          AND market_type IS NOT NULL)
    ),
    CONSTRAINT ck_user_predictions_bet_type CHECK (
        bet_type IS NULL OR
        (bet_type = 'EXACT_SCORE' AND predicted_home_goals IS NOT NULL AND predicted_away_goals IS NOT NULL) OR
        (bet_type IN ('SCORER', 'ASSIST') AND predicted_player_api_id IS NOT NULL) OR
        (bet_type = 'CARDS' AND predicted_cards_bucket IS NOT NULL)
    ),
    CONSTRAINT ck_user_predictions_market_type CHECK (
        market_type IS NULL OR
        (market_type IN ('COMPETITION_WINNER', 'WORST_RELEGATED') AND predicted_team_api_id IS NOT NULL) OR
        (market_type IN ('TOP_SCORER', 'TOP_ASSISTS', 'MOST_CLEAN_SHEETS_GK', 'MOST_CLEAN_SHEETS_DEF')
            AND predicted_player_api_id IS NOT NULL)
    )
);

CREATE UNIQUE INDEX uq_user_predictions_fixture ON user_predictions (user_id, fixture_api_id, bet_type) WHERE fixture_api_id IS NOT NULL;
CREATE UNIQUE INDEX uq_user_predictions_season ON user_predictions (user_id, league_api_id, season_year, market_type) WHERE market_type IS NOT NULL;
CREATE INDEX idx_user_predictions_user ON user_predictions (user_id);
CREATE INDEX idx_user_predictions_fixture ON user_predictions (fixture_api_id);
CREATE INDEX idx_user_predictions_season ON user_predictions (league_api_id, season_year);

CREATE TABLE season_market_results (
    id                      BIGINT       GENERATED ALWAYS AS IDENTITY,
    league_api_id           BIGINT       NOT NULL,
    season_year             INTEGER      NOT NULL,
    market_type             VARCHAR(32)  NOT NULL,
    winning_team_api_id     BIGINT,
    winning_player_api_id   BIGINT,
    resolved_at             TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_season_market_results PRIMARY KEY (id),
    CONSTRAINT uq_season_market_results UNIQUE (league_api_id, season_year, market_type),
    CONSTRAINT ck_season_market_results_winner CHECK (
        winning_team_api_id IS NOT NULL OR winning_player_api_id IS NOT NULL
    )
);

INSERT INTO point_rulesets (id, name, is_default, exact_score_points, winner_points, scorer_points, assist_points, cards_points, season_market_points, odd_multiplier, odds_bookmaker_api_id, created_at)
VALUES ('00000000-0000-0000-0000-000000000001', 'Default', TRUE, 3, 1, 1, 1, 1, 5, NULL, NULL, now());
