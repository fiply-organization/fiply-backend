CREATE TABLE event_publication (
    id                     UUID                     NOT NULL,
    listener_id            VARCHAR(255)             NOT NULL,
    event_type             VARCHAR(255)             NOT NULL,
    serialized_event       TEXT                     NOT NULL,
    publication_date       TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    completion_date        TIMESTAMP(6) WITH TIME ZONE,
    last_resubmission_date TIMESTAMP(6) WITH TIME ZONE,
    completion_attempts    INTEGER                  NOT NULL,
    status                 VARCHAR(255) CHECK (status IN ('PUBLISHED', 'PROCESSING', 'COMPLETED', 'FAILED', 'RESUBMITTED')),
    PRIMARY KEY (id)
);

CREATE INDEX idx_event_publication_event ON event_publication USING hash (serialized_event);
CREATE INDEX idx_event_publication_incomplete ON event_publication (publication_date) WHERE completion_date IS NULL;
