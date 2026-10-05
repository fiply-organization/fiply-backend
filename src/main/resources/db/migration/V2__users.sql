CREATE TABLE users (
    id            UUID         NOT NULL,
    login         VARCHAR(50)  NOT NULL,
    login_generated BOOLEAN    NOT NULL DEFAULT FALSE,
    login_changed_at TIMESTAMPTZ,
    email         VARCHAR(255) NOT NULL,
    avatar_url    VARCHAR(512),
    language      VARCHAR(8)   NOT NULL DEFAULT 'EN',
    role          VARCHAR(32)  NOT NULL,
    status        VARCHAR(32)  NOT NULL,
    points        INTEGER      NOT NULL DEFAULT 0,
    points_calculated_at TIMESTAMPTZ,
    created_at    TIMESTAMPTZ  NOT NULL,
    updated_at    TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_users PRIMARY KEY (id)
);

CREATE UNIQUE INDEX uq_users_login ON users (lower(login));
CREATE UNIQUE INDEX uq_users_email ON users (lower(email));

CREATE TABLE user_identities (
    id         UUID         NOT NULL,
    user_id    UUID         NOT NULL,
    provider   VARCHAR(16)  NOT NULL,
    subject    VARCHAR(255) NOT NULL,
    email      VARCHAR(255),
    created_at TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_user_identities PRIMARY KEY (id),
    CONSTRAINT fk_user_identities_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT uq_user_identities_provider_subject UNIQUE (provider, subject)
);

CREATE INDEX idx_user_identities_user ON user_identities (user_id);
CREATE INDEX idx_user_identities_email ON user_identities (email);
CREATE UNIQUE INDEX uq_user_identities_email_subject ON user_identities (lower(subject)) WHERE provider = 'EMAIL';

CREATE TABLE refresh_tokens (
    id         UUID        NOT NULL,
    user_id    UUID        NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    issued_at  TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    rotated_to UUID,
    CONSTRAINT pk_refresh_tokens PRIMARY KEY (id),
    CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash)
);

CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);

CREATE TABLE email_login_codes (
    id          UUID         NOT NULL,
    email       VARCHAR(255) NOT NULL,
    purpose     VARCHAR(32)  NOT NULL,
    user_id     UUID,
    code_hash   VARCHAR(64)  NOT NULL,
    attempts    INTEGER      NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ  NOT NULL,
    expires_at  TIMESTAMPTZ  NOT NULL,
    consumed_at TIMESTAMPTZ,
    CONSTRAINT pk_email_login_codes PRIMARY KEY (id),
    CONSTRAINT fk_email_login_codes_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_email_login_codes_purpose CHECK (
        (purpose = 'LOGIN' AND user_id IS NULL) OR
        (purpose = 'EMAIL_CHANGE' AND user_id IS NOT NULL) OR
        (purpose = 'EMAIL_CHANGE_CURRENT' AND user_id IS NOT NULL)
    )
);

CREATE INDEX idx_email_login_codes_email ON email_login_codes (email, purpose);
