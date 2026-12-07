CREATE TABLE player_blocks (
    id          UUID        NOT NULL,
    blocker_id  UUID        NOT NULL,
    blocked_id  UUID        NOT NULL,
    blocked_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_player_blocks PRIMARY KEY (id),
    CONSTRAINT uq_player_blocks_pair UNIQUE (blocker_id, blocked_id),
    CONSTRAINT ck_player_blocks_not_self CHECK (blocker_id <> blocked_id)
);

CREATE INDEX ix_player_blocks_blocked ON player_blocks (blocked_id);
