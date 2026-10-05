CREATE TABLE user_predictions (
    id                       UUID         NOT NULL,
    user_id                  UUID         NOT NULL,
    scope                    VARCHAR(8)   NOT NULL,
    fixture_api_id           BIGINT,
    fixture_league_api_id    BIGINT,
    fixture_season_year      INTEGER,
    kickoff_at               TIMESTAMPTZ,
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
    max_points               INTEGER      NOT NULL DEFAULT 0,
    created_at               TIMESTAMPTZ  NOT NULL,
    updated_at               TIMESTAMPTZ  NOT NULL,
    settled_at               TIMESTAMPTZ,
    held_at                  TIMESTAMPTZ,
    CONSTRAINT pk_user_predictions PRIMARY KEY (id),
    CONSTRAINT ck_user_predictions_scope CHECK (
        (scope = 'MATCH'  AND fixture_api_id IS NOT NULL
                          AND bet_type IS NOT NULL
                          AND fixture_league_api_id IS NOT NULL
                          AND kickoff_at IS NOT NULL
                          AND league_api_id IS NULL AND season_year IS NULL AND market_type IS NULL) OR
        (scope = 'SEASON' AND fixture_api_id IS NULL AND bet_type IS NULL
                          AND fixture_league_api_id IS NULL AND fixture_season_year IS NULL
                          AND kickoff_at IS NULL
                          AND league_api_id IS NOT NULL AND season_year IS NOT NULL
                          AND market_type IS NOT NULL)
    ),
    CONSTRAINT ck_user_predictions_bet_type CHECK (
        bet_type IS NULL OR
        (bet_type = 'EXACT_SCORE' AND predicted_home_goals IS NOT NULL AND predicted_away_goals IS NOT NULL) OR
        (bet_type IN ('SCORER', 'ASSIST') AND predicted_player_api_id IS NOT NULL) OR
        (bet_type = 'CARDS' AND predicted_cards_bucket IS NOT NULL)
    ),
    CONSTRAINT ck_user_predictions_market_pick CHECK (
        market_type IS NULL OR
        ((predicted_team_api_id IS NOT NULL) <> (predicted_player_api_id IS NOT NULL))
    )
);

CREATE UNIQUE INDEX uq_user_predictions_fixture ON user_predictions (user_id, fixture_api_id, bet_type) WHERE fixture_api_id IS NOT NULL;
CREATE UNIQUE INDEX uq_user_predictions_season ON user_predictions (user_id, league_api_id, season_year, market_type) WHERE market_type IS NOT NULL;
CREATE INDEX idx_user_predictions_user ON user_predictions (user_id);
CREATE INDEX idx_user_predictions_settled ON user_predictions (user_id, settled_at DESC) WHERE settled_at IS NOT NULL;
CREATE INDEX idx_user_predictions_fixture ON user_predictions (fixture_api_id);
CREATE INDEX idx_user_predictions_user_competition ON user_predictions (user_id, fixture_league_api_id) WHERE fixture_league_api_id IS NOT NULL;
CREATE INDEX idx_user_predictions_history ON user_predictions (user_id, kickoff_at DESC, fixture_api_id DESC) WHERE fixture_api_id IS NOT NULL;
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
    CONSTRAINT uq_season_market_results UNIQUE NULLS NOT DISTINCT
        (league_api_id, season_year, market_type, winning_team_api_id, winning_player_api_id),
    CONSTRAINT ck_season_market_results_winner CHECK (
        winning_team_api_id IS NOT NULL OR winning_player_api_id IS NOT NULL
    )
);
