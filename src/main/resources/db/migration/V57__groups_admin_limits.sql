ALTER TABLE groups ADD COLUMN member_limit INTEGER;
ALTER TABLE groups ADD COLUMN competition_limit INTEGER;
ALTER TABLE groups ADD CONSTRAINT ck_groups_member_limit_positive CHECK (member_limit > 0);
ALTER TABLE groups ADD CONSTRAINT ck_groups_competition_limit_positive CHECK (competition_limit > 0);
