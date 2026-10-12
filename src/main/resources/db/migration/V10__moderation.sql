CREATE TABLE player_reports (
    id           UUID        NOT NULL,
    reporter_id  UUID        NOT NULL,
    reported_id  UUID        NOT NULL,
    reason       VARCHAR(32) NOT NULL,
    reported_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_player_reports PRIMARY KEY (id),
    CONSTRAINT uq_player_reports_pair UNIQUE (reporter_id, reported_id),
    CONSTRAINT ck_player_reports_not_self CHECK (reporter_id <> reported_id)
);

CREATE INDEX ix_player_reports_reported ON player_reports (reported_id);
CREATE INDEX ix_player_reports_reported_at ON player_reports (reported_at DESC, id DESC);
