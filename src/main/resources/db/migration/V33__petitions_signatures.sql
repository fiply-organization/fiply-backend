CREATE TABLE petition_signatures (
    id                   UUID         PRIMARY KEY,
    petition             VARCHAR(64)  NOT NULL,
    email                VARCHAR(320) NOT NULL,
    display_name         VARCHAR(50)  NOT NULL,
    country              VARCHAR(2)   NOT NULL,
    city                 VARCHAR(80),
    language             VARCHAR(2)   NOT NULL,
    marketing_consent    BOOLEAN      NOT NULL,
    consent_version      VARCHAR(32)  NOT NULL,
    token_hash           VARCHAR(64)  NOT NULL,
    signed_at            TIMESTAMPTZ  NOT NULL,
    confirmation_sent_at TIMESTAMPTZ  NOT NULL,
    confirmed_at         TIMESTAMPTZ,
    CONSTRAINT uq_petition_signatures_email UNIQUE (petition, email),
    CONSTRAINT uq_petition_signatures_token UNIQUE (token_hash)
);

CREATE INDEX idx_petition_signatures_confirmed ON petition_signatures (petition) WHERE confirmed_at IS NOT NULL;
CREATE INDEX idx_petition_signatures_unconfirmed ON petition_signatures (confirmation_sent_at) WHERE confirmed_at IS NULL;
