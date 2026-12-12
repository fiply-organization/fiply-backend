INSERT INTO users (id, login, email, role, status, points, created_at, updated_at, language)
VALUES ('c4e00000-0000-0000-0000-000000000001', 'sup_boss',   'sup_boss@example.com',   'ADMIN', 'ACTIVE', 0, now(), now(), 'PL'),
       ('c4e00000-0000-0000-0000-000000000002', 'sup_player', 'sup_player@example.com', 'USER',  'ACTIVE', 0, now(), now(), 'PL'),
       ('c4e00000-0000-0000-0000-000000000003', 'sup_taken',  'sup_taken@example.com',  'USER',  'ACTIVE', 0, now(), now(), 'PL')
ON CONFLICT (id) DO NOTHING;

INSERT INTO user_identities (id, user_id, provider, subject, email, created_at)
VALUES ('c4d00000-0000-0000-0000-000000000002', 'c4e00000-0000-0000-0000-000000000002',
        'EMAIL', 'sup_player@example.com', 'sup_player@example.com', now())
ON CONFLICT (id) DO NOTHING;
