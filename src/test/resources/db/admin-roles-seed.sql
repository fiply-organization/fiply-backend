INSERT INTO users (id, login, email, role, status, points, created_at, updated_at, language)
VALUES ('b3e00000-0000-0000-0000-000000000001', 'role_boss_a', 'role_boss_a@example.com', 'ADMIN', 'ACTIVE', 0, now(), now(), 'PL'),
       ('b3e00000-0000-0000-0000-000000000002', 'role_boss_b', 'role_boss_b@example.com', 'ADMIN', 'ACTIVE', 0, now(), now(), 'PL'),
       ('b3e00000-0000-0000-0000-000000000003', 'role_player', 'role_player@example.com', 'USER',  'ACTIVE', 0, now(), now(), 'EN'),
       ('b3e00000-0000-0000-0000-000000000004', 'role_banned', 'role_banned@example.com', 'USER',  'SUSPENDED', 0, now(), now(), 'PL'),
       ('b3e00000-0000-0000-0000-000000000005', 'role_review', 'role_review@example.com', 'USER',  'ACTIVE', 0, now(), now(), 'EN')
ON CONFLICT (id) DO NOTHING;
