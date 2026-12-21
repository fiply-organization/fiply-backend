CREATE TABLE app_versions (
    platform              VARCHAR(10)  NOT NULL,
    latest_version        VARCHAR(20)  NOT NULL,
    min_supported_version VARCHAR(20),
    whats_new             TEXT[]       NOT NULL DEFAULT '{}',
    changed_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_app_versions PRIMARY KEY (platform)
);

INSERT INTO app_versions (platform, latest_version) VALUES ('IOS', '1.0.0'), ('ANDROID', '1.0.0');
