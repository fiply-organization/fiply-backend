CREATE TABLE season_market_voids (
    id             BIGINT       GENERATED ALWAYS AS IDENTITY,
    league_api_id  BIGINT       NOT NULL,
    season_year    INTEGER      NOT NULL,
    market_type    VARCHAR(32)  NOT NULL,
    voided_at      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_season_market_voids PRIMARY KEY (id),
    CONSTRAINT uq_season_market_voids UNIQUE (league_api_id, season_year, market_type)
);
