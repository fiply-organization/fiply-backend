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
