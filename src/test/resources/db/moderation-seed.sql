INSERT INTO users (id, login, email, role, status, points, created_at, updated_at)
VALUES ('40de0000-0000-0000-0000-000000000001', 'md_ala',    'md-ala@example.com',    'USER', 'ACTIVE',  0, now(), now()),
       ('40de0000-0000-0000-0000-000000000002', 'md_bartek', 'md-bartek@example.com', 'USER', 'ACTIVE',  0, now(), now()),
       ('40de0000-0000-0000-0000-000000000003', 'md_celina', 'md-celina@example.com', 'USER', 'ACTIVE',  0, now(), now()),
       ('40de0000-0000-0000-0000-000000000004', 'deleted_40de4', 'deleted-40de4@deleted.invalid', 'USER', 'DELETED', 0, now(), now())
ON CONFLICT (id) DO NOTHING;
