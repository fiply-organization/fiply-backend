CREATE TABLE user_achievements (
    id           UUID        NOT NULL,
    user_id      UUID        NOT NULL,
    code         VARCHAR(48) NOT NULL,
    unlocked_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_user_achievements PRIMARY KEY (id),
    CONSTRAINT uq_user_achievements UNIQUE (user_id, code)
);
