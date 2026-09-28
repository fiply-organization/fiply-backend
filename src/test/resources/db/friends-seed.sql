INSERT INTO users (id, login, email, role, status, points, created_at, updated_at)
VALUES ('f1e00000-0000-0000-0000-000000000001', 'fr_ala',    'fr-ala@example.com',     'USER', 'ACTIVE',  0, now(), now()),
       ('f1e00000-0000-0000-0000-000000000002', 'fr_bartek', 'fr-bartek@example.com',  'USER', 'ACTIVE',  0, now(), now()),
       ('f1e00000-0000-0000-0000-000000000003', 'fr_celina', 'fr-celina@example.com',  'USER', 'ACTIVE',  0, now(), now()),
       ('f1e00000-0000-0000-0000-000000000004', 'deleted_f1e4', 'deleted-f1e4@deleted.invalid', 'USER', 'DELETED', 0, now(), now())
ON CONFLICT (id) DO NOTHING;
