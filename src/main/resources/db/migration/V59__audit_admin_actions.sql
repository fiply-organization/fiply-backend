CREATE TABLE admin_actions (
    id          UUID         NOT NULL,
    admin_id    UUID         NOT NULL,
    action      VARCHAR(40)  NOT NULL,
    target_type VARCHAR(20)  NOT NULL,
    target_id   VARCHAR(64)  NOT NULL,
    detail      VARCHAR(500),
    acted_at    TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_admin_actions PRIMARY KEY (id)
);

CREATE INDEX ix_admin_actions_acted_at ON admin_actions (acted_at DESC, id);
CREATE INDEX ix_admin_actions_target ON admin_actions (target_type, target_id, acted_at DESC);
