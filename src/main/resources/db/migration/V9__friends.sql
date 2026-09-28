CREATE TABLE friendships (
    id           UUID        NOT NULL,
    inviter_id   UUID        NOT NULL,
    invitee_id   UUID        NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,
    accepted_at  TIMESTAMPTZ,
    CONSTRAINT pk_friendships PRIMARY KEY (id),
    CONSTRAINT ck_friendships_not_self CHECK (inviter_id <> invitee_id)
);

CREATE UNIQUE INDEX uq_friendships_pair
    ON friendships (LEAST(inviter_id, invitee_id), GREATEST(inviter_id, invitee_id));
CREATE INDEX ix_friendships_inviter ON friendships (inviter_id);
CREATE INDEX ix_friendships_invitee ON friendships (invitee_id);

CREATE TABLE friend_links (
    user_id     UUID        NOT NULL,
    code        VARCHAR(8)  NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_friend_links PRIMARY KEY (user_id),
    CONSTRAINT uq_friend_links_code UNIQUE (code)
);
