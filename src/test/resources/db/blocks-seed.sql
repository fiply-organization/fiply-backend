INSERT INTO users (id, login, email, role, status, points, created_at, updated_at)
VALUES ('b10c0000-0000-0000-0000-000000000001', 'bl_ala',    'bl-ala@example.com',    'USER', 'ACTIVE',  0, now(), now()),
       ('b10c0000-0000-0000-0000-000000000002', 'bl_bartek', 'bl-bartek@example.com', 'USER', 'ACTIVE',  0, now(), now()),
       ('b10c0000-0000-0000-0000-000000000003', 'bl_celina', 'bl-celina@example.com', 'USER', 'ACTIVE',  0, now(), now()),
       ('b10c0000-0000-0000-0000-000000000004', 'deleted_b10c4', 'deleted-b10c4@deleted.invalid', 'USER', 'DELETED', 0, now(), now())
ON CONFLICT (id) DO NOTHING;
