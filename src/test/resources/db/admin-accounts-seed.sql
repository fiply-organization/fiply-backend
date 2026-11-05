INSERT INTO users (id, login, email, role, status, points, created_at, updated_at)
VALUES ('b2e00000-0000-0000-0000-000000000001', 'adm_boss',   'adm_boss@example.com',   'ADMIN', 'ACTIVE', 0, now(), now()),
       ('b2e00000-0000-0000-0000-000000000002', 'adm_target', 'adm_target@example.com', 'USER',  'ACTIVE', 0, now(), now()),
       ('b2e00000-0000-0000-0000-000000000003', 'adm_peer',   'adm_peer@example.com',   'ADMIN', 'ACTIVE', 0, now(), now()),
       ('b2e00000-0000-0000-0000-000000000004', 'adm_gone',   'adm_gone@example.com',   'USER',  'ACTIVE', 0, now(), now())
ON CONFLICT (id) DO NOTHING;
