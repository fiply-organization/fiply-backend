INSERT INTO users (id, login, email, role, status, points, created_at, updated_at)
VALUES ('92e00000-0000-0000-0000-000000000001', 'owner',    'owner@example.com',    'USER', 'ACTIVE', 0, now(), now()),
       ('92e00000-0000-0000-0000-000000000002', 'friend',   'friend@example.com',   'USER', 'ACTIVE', 0, now(), now()),
       ('92e00000-0000-0000-0000-000000000003', 'outsider', 'outsider@example.com', 'USER', 'ACTIVE', 0, now(), now())
ON CONFLICT (id) DO NOTHING;
