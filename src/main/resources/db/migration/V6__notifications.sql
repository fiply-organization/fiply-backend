CREATE TABLE device_tokens (
    id            BIGINT       GENERATED ALWAYS AS IDENTITY,
    user_id       UUID         NOT NULL,
    token         VARCHAR(512) NOT NULL,
    platform      VARCHAR(16)  NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL,
    last_seen_at  TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_device_tokens PRIMARY KEY (id),
    CONSTRAINT uq_device_tokens_token UNIQUE (token)
);

CREATE INDEX idx_device_tokens_user ON device_tokens (user_id);

CREATE TABLE notification_settings (
    user_id      UUID        NOT NULL,
    match_start  BOOLEAN     NOT NULL DEFAULT TRUE,
    match_goals  BOOLEAN     NOT NULL DEFAULT TRUE,
    match_results BOOLEAN    NOT NULL DEFAULT TRUE,
    friends      BOOLEAN     NOT NULL DEFAULT TRUE,
    groups       BOOLEAN     NOT NULL DEFAULT TRUE,
    muted        BOOLEAN     NOT NULL DEFAULT FALSE,
    muted_until  TIMESTAMPTZ,
    updated_at   TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_notification_settings PRIMARY KEY (user_id),
    CONSTRAINT ck_notification_settings_mute CHECK (muted OR muted_until IS NULL)
);
