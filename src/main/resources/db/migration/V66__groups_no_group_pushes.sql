CREATE TABLE no_group_pushes (
    user_id  UUID        NOT NULL,
    sent_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_no_group_pushes PRIMARY KEY (user_id)
);
