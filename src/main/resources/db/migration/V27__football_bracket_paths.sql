CREATE TABLE bracket_paths (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY,
    season_id          BIGINT      NOT NULL,
    round              VARCHAR(24) NOT NULL,
    position           INTEGER     NOT NULL,
    first_team_api_id  BIGINT      NOT NULL,
    second_team_api_id BIGINT      NOT NULL,
    CONSTRAINT pk_bracket_paths PRIMARY KEY (id),
    CONSTRAINT fk_bracket_paths_season FOREIGN KEY (season_id) REFERENCES seasons (id),
    CONSTRAINT uq_bracket_paths_position UNIQUE (season_id, position)
);
