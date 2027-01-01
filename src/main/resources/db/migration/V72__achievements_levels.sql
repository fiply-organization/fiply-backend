CREATE TABLE player_achievement_levels (
    id               UUID         NOT NULL,
    user_id          UUID         NOT NULL,
    achievement_key  VARCHAR(32)  NOT NULL,
    level            INTEGER      NOT NULL,
    earned_at        TIMESTAMPTZ  NOT NULL,
    seen_at          TIMESTAMPTZ,
    CONSTRAINT pk_player_achievement_levels PRIMARY KEY (id),
    CONSTRAINT uq_player_achievement_levels UNIQUE (user_id, achievement_key, level),
    CONSTRAINT ck_player_achievement_levels_level CHECK (level >= 1)
);
