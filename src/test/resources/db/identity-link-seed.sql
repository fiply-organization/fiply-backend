DELETE FROM group_leagues WHERE group_id IN ('98a00000-0000-0000-0000-000000000001',
                                             '98a00000-0000-0000-0000-000000000002');
DELETE FROM group_members WHERE group_id IN ('98a00000-0000-0000-0000-000000000001',
                                             '98a00000-0000-0000-0000-000000000002');
DELETE FROM groups WHERE id IN ('98a00000-0000-0000-0000-000000000001',
                                '98a00000-0000-0000-0000-000000000002');
DELETE FROM refresh_tokens WHERE user_id IN ('98e00000-0000-0000-0000-000000000001',
                                             '98e00000-0000-0000-0000-000000000002',
                                             '98e00000-0000-0000-0000-000000000003',
                                             '98e00000-0000-0000-0000-000000000004');
DELETE FROM user_identities WHERE user_id IN ('98e00000-0000-0000-0000-000000000001',
                                              '98e00000-0000-0000-0000-000000000002',
                                              '98e00000-0000-0000-0000-000000000003',
                                              '98e00000-0000-0000-0000-000000000004');
DELETE FROM user_identities WHERE subject IN ('apple-relay', 'google-busy', 'google-new');
DELETE FROM users WHERE id IN ('98e00000-0000-0000-0000-000000000001',
                               '98e00000-0000-0000-0000-000000000002',
                               '98e00000-0000-0000-0000-000000000003',
                               '98e00000-0000-0000-0000-000000000004');

INSERT INTO users (id, login, login_generated, email, role, status, points, created_at, updated_at)
VALUES ('98e00000-0000-0000-0000-000000000001', 'linkmain', FALSE, 'main@example.com', 'USER', 'ACTIVE', 9, now(), now()),
       ('98e00000-0000-0000-0000-000000000002', 'linkrelay', FALSE, 'relay@privaterelay.appleid.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('98e00000-0000-0000-0000-000000000003', 'linkbusy', FALSE, 'busy@example.com', 'USER', 'ACTIVE', 4, now(), now()),
       ('98e00000-0000-0000-0000-000000000004', 'linkfresh', FALSE, 'fresh@example.com', 'USER', 'ACTIVE', 0, now(), now());

INSERT INTO user_identities (id, user_id, provider, subject, email, created_at)
VALUES ('98d00000-0000-0000-0000-000000000001', '98e00000-0000-0000-0000-000000000001',
        'EMAIL', 'main@example.com', 'main@example.com', now()),
       ('98d00000-0000-0000-0000-000000000002', '98e00000-0000-0000-0000-000000000002',
        'APPLE', 'apple-relay', 'relay@privaterelay.appleid.com', now()),
       ('98d00000-0000-0000-0000-000000000003', '98e00000-0000-0000-0000-000000000003',
        'GOOGLE', 'google-busy', 'busy@example.com', now()),
       ('98d00000-0000-0000-0000-000000000004', '98e00000-0000-0000-0000-000000000004',
        'EMAIL', 'fresh@example.com', 'fresh@example.com', now());

INSERT INTO groups (id, name, invite_code, created_at)
VALUES ('98a00000-0000-0000-0000-000000000001', 'Main player group', 'SEEDLNK1', now()),
       ('98a00000-0000-0000-0000-000000000002', 'Busy player group', 'SEEDLNK2', now());

INSERT INTO group_members (group_id, user_id, role, joined_at)
VALUES ('98a00000-0000-0000-0000-000000000001', '98e00000-0000-0000-0000-000000000001', 'OWNER', now()),
       ('98a00000-0000-0000-0000-000000000002', '98e00000-0000-0000-0000-000000000003', 'OWNER', now());
