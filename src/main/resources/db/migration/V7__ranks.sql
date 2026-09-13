CREATE TABLE player_ranks (
    user_id             UUID        NOT NULL,
    tier                VARCHAR(16) NOT NULL,
    rating              INTEGER     NOT NULL,
    settled_predictions INTEGER     NOT NULL,
    won_predictions     INTEGER     NOT NULL DEFAULT 0,
    changed_at          TIMESTAMPTZ NOT NULL,
    updated_at          TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_player_ranks PRIMARY KEY (user_id)
);

CREATE TABLE rank_changes (
    id            BIGINT      GENERATED ALWAYS AS IDENTITY,
    user_id       UUID        NOT NULL,
    previous_tier VARCHAR(16),
    tier          VARCHAR(16) NOT NULL,
    rating        INTEGER     NOT NULL,
    changed_at    TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_rank_changes PRIMARY KEY (id)
);

CREATE INDEX idx_rank_changes_user ON rank_changes (user_id, changed_at DESC);
