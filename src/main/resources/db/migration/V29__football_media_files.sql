CREATE TABLE media_files (
    id            BIGINT GENERATED ALWAYS AS IDENTITY,
    source_url    VARCHAR(512) NOT NULL,
    path          VARCHAR(512) NOT NULL,
    content_type  VARCHAR(100) NOT NULL,
    size_bytes    INTEGER      NOT NULL,
    sha256        VARCHAR(64)  NOT NULL,
    fetched_at    TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_media_files PRIMARY KEY (id),
    CONSTRAINT uq_media_files_source_url UNIQUE (source_url)
);
