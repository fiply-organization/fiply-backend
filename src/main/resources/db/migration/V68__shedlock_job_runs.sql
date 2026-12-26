CREATE TABLE job_runs (
    name           VARCHAR(64) NOT NULL,
    finished_at    TIMESTAMPTZ NOT NULL,
    duration_ms    BIGINT      NOT NULL,
    succeeded      BOOLEAN     NOT NULL,
    last_failed_at TIMESTAMPTZ,
    last_error     VARCHAR(500),
    CONSTRAINT pk_job_runs PRIMARY KEY (name)
);

DELETE FROM shedlock WHERE name = 'leaderboard.snapshot';
