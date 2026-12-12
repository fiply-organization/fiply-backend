CREATE TABLE player_warnings (
    id              UUID         NOT NULL,
    user_id         UUID         NOT NULL,
    admin_id        UUID,
    report_id       UUID,
    message         VARCHAR(500) NOT NULL,
    warned_at       TIMESTAMPTZ  NOT NULL,
    acknowledged_at TIMESTAMPTZ,
    CONSTRAINT pk_player_warnings PRIMARY KEY (id)
);

CREATE INDEX ix_player_warnings_user ON player_warnings (user_id, warned_at DESC);
