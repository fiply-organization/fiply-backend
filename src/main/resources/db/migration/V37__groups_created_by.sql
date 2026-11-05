ALTER TABLE groups ADD COLUMN created_by UUID;

UPDATE groups g
SET created_by = m.user_id
FROM group_members m
WHERE m.group_id = g.id AND m.role = 'OWNER';

CREATE INDEX idx_groups_created_by ON groups (created_by);
