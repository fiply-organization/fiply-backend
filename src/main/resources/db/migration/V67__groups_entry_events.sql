CREATE TABLE group_entry_events (
    id          BIGINT GENERATED ALWAYS AS IDENTITY,
    kind        VARCHAR(32) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_group_entry_events PRIMARY KEY (id)
);

CREATE INDEX idx_group_entry_events_occurred_at ON group_entry_events (occurred_at);
