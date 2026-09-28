-- Dev-only seed for the groups read-model. NOT on the Flyway classpath.
-- Run against a running stack (memberships need users provisioned at runtime):
--   docker compose exec -T postgres psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" < dev/seed-dev-groups.sql
-- Rerunnable: every statement is idempotent (ON CONFLICT DO NOTHING).

INSERT INTO groups (id, name, invite_code, created_at) VALUES
    ('00000000-0000-0000-0000-0000000000a1', 'Ekipa z pracy', 'DEVWRKAA', now()),
    ('00000000-0000-0000-0000-0000000000a2', 'Studia', 'DEVUNVBB', now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO group_leagues (group_id, league_api_id) VALUES
    ('00000000-0000-0000-0000-0000000000a1', 1001),
    ('00000000-0000-0000-0000-0000000000a1', 1002),
    ('00000000-0000-0000-0000-0000000000a2', 1001),
    ('00000000-0000-0000-0000-0000000000a2', 1002)
ON CONFLICT (group_id, league_api_id) DO NOTHING;

-- The oldest account owns both groups. A group without an OWNER is a state the app cannot
-- produce and cannot repair: handing over, dissolving and removing a member all refuse.
INSERT INTO group_members (group_id, user_id, role, joined_at)
SELECT g.id, u.id, 'OWNER', now()
FROM groups g
CROSS JOIN LATERAL (SELECT id FROM users ORDER BY created_at, id LIMIT 1) u
WHERE g.id IN ('00000000-0000-0000-0000-0000000000a1', '00000000-0000-0000-0000-0000000000a2')
ON CONFLICT (group_id, user_id) DO NOTHING;

INSERT INTO group_members (group_id, user_id, role, joined_at)
SELECT g.id, u.id, 'MEMBER', now()
FROM groups g
CROSS JOIN users u
WHERE g.id IN ('00000000-0000-0000-0000-0000000000a1', '00000000-0000-0000-0000-0000000000a2')
  AND u.id <> (SELECT id FROM users ORDER BY created_at, id LIMIT 1)
ON CONFLICT (group_id, user_id) DO NOTHING;
