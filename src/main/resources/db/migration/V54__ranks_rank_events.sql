CREATE TABLE rank_events (
    id            BIGSERIAL    PRIMARY KEY,
    user_id       UUID         NOT NULL,
    sport         VARCHAR(16)  NOT NULL,
    season_key    VARCHAR(16)  NOT NULL,
    kind          VARCHAR(16)  NOT NULL,
    previous_tier VARCHAR(16),
    tier          VARCHAR(16)  NOT NULL,
    occurred_at   TIMESTAMPTZ  NOT NULL,
    seen_at       TIMESTAMPTZ
);

CREATE INDEX ix_rank_events_season ON rank_events (user_id, sport, season_key);
CREATE INDEX ix_rank_events_unseen ON rank_events (user_id, sport) WHERE seen_at IS NULL;
CREATE INDEX ix_rank_events_season_kind ON rank_events (sport, season_key, kind);

CREATE TABLE rank_announcements (
    sport        VARCHAR(16) NOT NULL,
    season_key   VARCHAR(16) NOT NULL,
    kind         VARCHAR(16) NOT NULL,
    announced_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (sport, season_key, kind)
);
