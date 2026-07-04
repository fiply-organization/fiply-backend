CREATE TABLE users (
    id            UUID         NOT NULL,
    external_id   VARCHAR(255) NOT NULL,
    login         VARCHAR(50)  NOT NULL,
    email         VARCHAR(255) NOT NULL,
    avatar_url    VARCHAR(512),
    role          VARCHAR(32)  NOT NULL,
    status        VARCHAR(32)  NOT NULL,
    points        INTEGER      NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ  NOT NULL,
    updated_at    TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uq_users_external_id UNIQUE (external_id),
    CONSTRAINT uq_users_login       UNIQUE (login),
    CONSTRAINT uq_users_email       UNIQUE (email)
);
