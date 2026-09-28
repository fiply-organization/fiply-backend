DELETE FROM user_predictions WHERE user_id IN ('9ae00000-0000-0000-0000-000000000001',
                                              '9ae00000-0000-0000-0000-000000000002',
                                              '9ae00000-0000-0000-0000-000000000003',
                                              '9ae00000-0000-0000-0000-000000000004');
DELETE FROM group_leagues WHERE group_id = '9aa00000-0000-0000-0000-000000000001';
DELETE FROM group_members WHERE group_id = '9aa00000-0000-0000-0000-000000000001';
DELETE FROM groups WHERE id = '9aa00000-0000-0000-0000-000000000001';
DELETE FROM device_tokens WHERE user_id = '9ae00000-0000-0000-0000-000000000001';
DELETE FROM notification_settings WHERE user_id = '9ae00000-0000-0000-0000-000000000001';
DELETE FROM email_login_codes WHERE email LIKE '%@abandon.example.com';
DELETE FROM refresh_tokens WHERE user_id IN ('9ae00000-0000-0000-0000-000000000001',
                                             '9ae00000-0000-0000-0000-000000000002',
                                             '9ae00000-0000-0000-0000-000000000003',
                                             '9ae00000-0000-0000-0000-000000000004');
DELETE FROM user_identities WHERE lower(email) LIKE '%@abandon.example.com';
DELETE FROM users WHERE lower(email) LIKE '%@abandon.example.com';

INSERT INTO users (id, login, login_generated, email, role, status, points, created_at, updated_at)
VALUES ('9ae00000-0000-0000-0000-000000000001', 'freshplayer', TRUE, 'fresh@abandon.example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('9ae00000-0000-0000-0000-000000000002', 'Named Player', FALSE, 'named@abandon.example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('9ae00000-0000-0000-0000-000000000003', 'bettor', TRUE, 'bettor@abandon.example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('9ae00000-0000-0000-0000-000000000004', 'joiner', TRUE, 'joiner@abandon.example.com', 'USER', 'ACTIVE', 0, now(), now());

INSERT INTO user_identities (id, user_id, provider, subject, email, created_at)
VALUES ('9ad00000-0000-0000-0000-000000000001', '9ae00000-0000-0000-0000-000000000001',
        'EMAIL', 'fresh@abandon.example.com', 'fresh@abandon.example.com', now());

INSERT INTO refresh_tokens (id, user_id, token_hash, issued_at, expires_at)
VALUES ('9ac00000-0000-0000-0000-000000000001', '9ae00000-0000-0000-0000-000000000001',
        'hash-of-an-abandoned-sign-up', now(), now() + interval '30 days');

INSERT INTO email_login_codes (id, email, purpose, user_id, code_hash, attempts, created_at, expires_at, consumed_at)
VALUES ('9af00000-0000-0000-0000-000000000001', 'fresh@abandon.example.com', 'LOGIN', NULL,
        'hash-of-the-code-that-created-it', 0, now(), now() + interval '10 minutes', now());

INSERT INTO device_tokens (user_id, token, platform, created_at, last_seen_at)
VALUES ('9ae00000-0000-0000-0000-000000000001', 'device-of-an-abandoned-sign-up', 'IOS', now(), now());

INSERT INTO notification_settings (user_id, match_goals, match_results, muted, updated_at)
VALUES ('9ae00000-0000-0000-0000-000000000001', TRUE, TRUE, FALSE, now());

INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, kickoff_at, bet_type,
                              predicted_home_goals, predicted_away_goals, result, global_points, created_at, updated_at)
VALUES ('9a100000-0000-0000-0000-000000000001', '9ae00000-0000-0000-0000-000000000003', 'MATCH', 978001, 1001,
        now() + interval '2 days', 'EXACT_SCORE', 2, 1, 'PENDING', 0, now(), now());

INSERT INTO groups (id, name, invite_code, created_at)
VALUES ('9aa00000-0000-0000-0000-000000000001', 'Group with a nameless member', 'SEEDABN1', now());

INSERT INTO group_members (group_id, user_id, role, joined_at)
VALUES ('9aa00000-0000-0000-0000-000000000001', '9ae00000-0000-0000-0000-000000000002', 'OWNER', now()),
       ('9aa00000-0000-0000-0000-000000000001', '9ae00000-0000-0000-0000-000000000004', 'MEMBER', now());
