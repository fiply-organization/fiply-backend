CREATE TABLE squad_members (
    id            BIGINT GENERATED ALWAYS AS IDENTITY,
    team_id       BIGINT  NOT NULL,
    player_id     BIGINT  NOT NULL,
    shirt_number  INTEGER,
    CONSTRAINT pk_squad_members PRIMARY KEY (id),
    CONSTRAINT uq_squad_members_team_player UNIQUE (team_id, player_id),
    CONSTRAINT fk_squad_members_team FOREIGN KEY (team_id) REFERENCES teams (id),
    CONSTRAINT fk_squad_members_player FOREIGN KEY (player_id) REFERENCES players (id)
);

CREATE INDEX idx_squad_members_player ON squad_members (player_id);

INSERT INTO squad_members (team_id, player_id, shirt_number)
SELECT team_id, id, shirt_number FROM players WHERE team_id IS NOT NULL;
