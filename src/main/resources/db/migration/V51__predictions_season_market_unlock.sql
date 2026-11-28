CREATE TABLE season_market_unlock (
    id         SMALLINT    NOT NULL,
    unlocked   BOOLEAN     NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_season_market_unlock PRIMARY KEY (id),
    CONSTRAINT ck_season_market_unlock_single_row CHECK (id = 1)
);

INSERT INTO season_market_unlock (id, unlocked, changed_at) VALUES (1, FALSE, now());
