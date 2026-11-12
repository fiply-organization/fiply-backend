CREATE TABLE group_invitations (
    id          BIGINT GENERATED ALWAYS AS IDENTITY,
    group_id    UUID        NOT NULL,
    invitee_id  UUID        NOT NULL,
    inviter_id  UUID        NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_group_invitations PRIMARY KEY (id),
    CONSTRAINT fk_group_invitations_group FOREIGN KEY (group_id) REFERENCES groups (id) ON DELETE CASCADE,
    CONSTRAINT uq_group_invitations_group_invitee UNIQUE (group_id, invitee_id),
    CONSTRAINT ck_group_invitations_not_self CHECK (inviter_id <> invitee_id)
);

CREATE INDEX idx_group_invitations_invitee ON group_invitations (invitee_id);
CREATE INDEX idx_group_invitations_inviter ON group_invitations (inviter_id);
