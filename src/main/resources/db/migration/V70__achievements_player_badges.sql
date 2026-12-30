CREATE TABLE player_badges (
    id              UUID         NOT NULL,
    user_id         UUID         NOT NULL,
    sport           VARCHAR(16)  NOT NULL,
    badge_key       VARCHAR(32)  NOT NULL,
    challenge_type  VARCHAR(48)  NOT NULL,
    target          INTEGER      NOT NULL,
    earned_at       TIMESTAMPTZ  NOT NULL,
    seen_at         TIMESTAMPTZ,
    CONSTRAINT pk_player_badges PRIMARY KEY (id),
    CONSTRAINT uq_player_badges UNIQUE (user_id, sport, badge_key)
);
