CREATE TABLE point_rulesets (
    id                     UUID          NOT NULL,
    name                   VARCHAR(80)   NOT NULL,
    is_default             BOOLEAN       NOT NULL DEFAULT FALSE,
    exact_score_points     INTEGER       NOT NULL,
    winner_points          INTEGER       NOT NULL,
    scorer_points          INTEGER       NOT NULL,
    assist_points          INTEGER       NOT NULL,
    cards_points           INTEGER       NOT NULL,
    odd_multiplier         NUMERIC(10,2),
    odds_bookmaker_api_id  BIGINT,
    created_at             TIMESTAMPTZ   NOT NULL,
    CONSTRAINT pk_point_rulesets PRIMARY KEY (id)
);

CREATE UNIQUE INDEX uq_point_rulesets_default ON point_rulesets (is_default) WHERE is_default;

CREATE TABLE groups (
    id          UUID         NOT NULL,
    name        VARCHAR(120) NOT NULL,
    invite_code VARCHAR(16)  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_groups PRIMARY KEY (id),
    CONSTRAINT uq_groups_invite_code UNIQUE (invite_code)
);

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
    group_id       UUID        NOT NULL,
    league_api_id  BIGINT      NOT NULL,
    season_year    INTEGER     NOT NULL,
    finished_at    TIMESTAMPTZ,
    CONSTRAINT pk_group_leagues PRIMARY KEY (id),
    CONSTRAINT fk_group_leagues_group FOREIGN KEY (group_id) REFERENCES groups (id),
    CONSTRAINT uq_group_leagues_group_season UNIQUE (group_id, league_api_id, season_year)
);

CREATE UNIQUE INDEX uq_group_leagues_active ON group_leagues (group_id, league_api_id) WHERE finished_at IS NULL;
CREATE INDEX idx_group_leagues_group ON group_leagues (group_id);

CREATE TABLE group_season_members (
    id             BIGINT GENERATED ALWAYS AS IDENTITY,
    group_id       UUID        NOT NULL,
    league_api_id  BIGINT      NOT NULL,
    season_year    INTEGER     NOT NULL,
    user_id        UUID        NOT NULL,
    CONSTRAINT pk_group_season_members PRIMARY KEY (id),
    CONSTRAINT fk_group_season_members_group FOREIGN KEY (group_id) REFERENCES groups (id),
    CONSTRAINT uq_group_season_members UNIQUE (group_id, league_api_id, season_year, user_id)
);

CREATE INDEX idx_group_season_members_user ON group_season_members (user_id);

INSERT INTO point_rulesets (id, name, is_default, exact_score_points, winner_points, scorer_points, assist_points, cards_points, odd_multiplier, odds_bookmaker_api_id, created_at)
VALUES ('00000000-0000-0000-0000-000000000001', 'Default', TRUE, 4, 2, 2, 2, 1, NULL, NULL, now());
