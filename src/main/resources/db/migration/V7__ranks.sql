CREATE TABLE rank_seasons (
    id          BIGINT      GENERATED ALWAYS AS IDENTITY,
    sport       VARCHAR(16) NOT NULL,
    season_key  VARCHAR(16) NOT NULL,
    starts_on   DATE        NOT NULL,
    ends_on     DATE        NOT NULL,
    frozen_at   TIMESTAMPTZ,
    CONSTRAINT pk_rank_seasons PRIMARY KEY (id),
    CONSTRAINT uq_rank_seasons UNIQUE (sport, season_key)
);

CREATE TABLE player_rank_seasons (
    id                    BIGINT           GENERATED ALWAYS AS IDENTITY,
    user_id               UUID             NOT NULL,
    sport                 VARCHAR(16)      NOT NULL,
    season_key            VARCHAR(16)      NOT NULL,
    settled_count         INTEGER          NOT NULL,
    tier                  VARCHAR(16)      NOT NULL,
    tier_index            INTEGER          NOT NULL,
    bar                   DOUBLE PRECISION NOT NULL,
    shield_left           INTEGER          NOT NULL,
    bets_since_placement  INTEGER          NOT NULL,
    accuracy              DOUBLE PRECISION,
    form_z                DOUBLE PRECISION,
    peak_tier             VARCHAR(16),
    changed_at            TIMESTAMPTZ,
    last_settled_at       TIMESTAMPTZ,
    last_bet_id           UUID,
    updated_at            TIMESTAMPTZ      NOT NULL,
    CONSTRAINT pk_player_rank_seasons PRIMARY KEY (id),
    CONSTRAINT uq_player_rank_seasons UNIQUE (user_id, sport, season_key)
);

CREATE INDEX idx_player_rank_seasons_ladder
    ON player_rank_seasons (sport, season_key, tier_index DESC, bar DESC, accuracy DESC);

CREATE TABLE rank_changes (
    id            BIGINT           GENERATED ALWAYS AS IDENTITY,
    user_id       UUID             NOT NULL,
    sport         VARCHAR(16)      NOT NULL,
    season_key    VARCHAR(16)      NOT NULL,
    previous_tier VARCHAR(16),
    tier          VARCHAR(16)      NOT NULL,
    bar           DOUBLE PRECISION NOT NULL,
    bet_id        UUID             NOT NULL,
    changed_at    TIMESTAMPTZ      NOT NULL,
    CONSTRAINT pk_rank_changes PRIMARY KEY (id)
);

CREATE INDEX idx_rank_changes_user ON rank_changes (user_id, sport, changed_at DESC);

CREATE TABLE rank_days (
    id             BIGINT           GENERATED ALWAYS AS IDENTITY,
    user_id        UUID             NOT NULL,
    sport          VARCHAR(16)      NOT NULL,
    season_key     VARCHAR(16)      NOT NULL,
    day            DATE             NOT NULL,
    tier           VARCHAR(16)      NOT NULL,
    tier_index     INTEGER          NOT NULL,
    bar            DOUBLE PRECISION NOT NULL,
    settled_count  INTEGER          NOT NULL,
    accuracy       DOUBLE PRECISION,
    CONSTRAINT pk_rank_days PRIMARY KEY (id),
    CONSTRAINT uq_rank_days UNIQUE (user_id, sport, season_key, day)
);
