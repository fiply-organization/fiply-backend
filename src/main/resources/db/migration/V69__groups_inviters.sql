CREATE TABLE group_inviters (
    user_id           UUID        NOT NULL,
    first_invited_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_group_inviters PRIMARY KEY (user_id)
);
