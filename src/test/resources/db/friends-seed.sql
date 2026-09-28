INSERT INTO users (id, login, email, role, status, points, created_at, updated_at)
VALUES ('93e00000-0000-0000-0000-000000000001', 'ala',     'ala@example.com',     'USER', 'ACTIVE',  0, now(), now()),
       ('93e00000-0000-0000-0000-000000000002', 'bartek',  'bartek@example.com',  'USER', 'ACTIVE',  0, now(), now()),
       ('93e00000-0000-0000-0000-000000000003', 'celina',  'celina@example.com',  'USER', 'ACTIVE',  0, now(), now()),
       ('93e00000-0000-0000-0000-000000000004', 'deleted_93e4', 'deleted-93e4@deleted.invalid', 'USER', 'DELETED', 0, now(), now())
ON CONFLICT (id) DO NOTHING;
