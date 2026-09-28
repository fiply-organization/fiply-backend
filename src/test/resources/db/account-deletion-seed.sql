DELETE FROM group_leagues WHERE group_id IN ('99a00000-0000-0000-0000-000000000001',
                                             '99a00000-0000-0000-0000-000000000002',
                                             '99a00000-0000-0000-0000-000000000003');
DELETE FROM group_members WHERE group_id IN ('99a00000-0000-0000-0000-000000000001',
                                             '99a00000-0000-0000-0000-000000000002',
                                             '99a00000-0000-0000-0000-000000000003');
DELETE FROM groups WHERE id IN ('99a00000-0000-0000-0000-000000000001',
                                '99a00000-0000-0000-0000-000000000002',
                                '99a00000-0000-0000-0000-000000000003');
DELETE FROM refresh_tokens WHERE user_id IN ('99e00000-0000-0000-0000-000000000001',
                                             '99e00000-0000-0000-0000-000000000002',
                                             '99e00000-0000-0000-0000-000000000003');
DELETE FROM user_identities WHERE user_id IN ('99e00000-0000-0000-0000-000000000001',
                                              '99e00000-0000-0000-0000-000000000002',
                                              '99e00000-0000-0000-0000-000000000003');
DELETE FROM device_tokens WHERE user_id IN ('99e00000-0000-0000-0000-000000000001',
                                            '99e00000-0000-0000-0000-000000000002',
                                            '99e00000-0000-0000-0000-000000000003');
DELETE FROM notification_settings WHERE user_id IN ('99e00000-0000-0000-0000-000000000001',
                                                    '99e00000-0000-0000-0000-000000000002',
                                                    '99e00000-0000-0000-0000-000000000003');
DELETE FROM users WHERE id IN ('99e00000-0000-0000-0000-000000000001',
                               '99e00000-0000-0000-0000-000000000002',
                               '99e00000-0000-0000-0000-000000000003');

INSERT INTO users (id, login, email, role, status, points, created_at, updated_at)
VALUES ('99e00000-0000-0000-0000-000000000001', 'leaving', 'leaving@example.com', 'USER', 'ACTIVE', 12, now(), now()),
       ('99e00000-0000-0000-0000-000000000002', 'staying', 'staying@example.com', 'USER', 'ACTIVE', 7, now(), now()),
       ('99e00000-0000-0000-0000-000000000003', 'leader', 'leader@example.com', 'USER', 'ACTIVE', 3, now(), now());

INSERT INTO user_identities (id, user_id, provider, subject, email, created_at)
VALUES ('99d00000-0000-0000-0000-000000000001', '99e00000-0000-0000-0000-000000000001',
        'EMAIL', 'leaving@example.com', 'leaving@example.com', now());

INSERT INTO refresh_tokens (id, user_id, token_hash, issued_at, expires_at)
VALUES ('99c00000-0000-0000-0000-000000000001', '99e00000-0000-0000-0000-000000000001',
        'hash-of-a-live-session', now(), now() + interval '30 days');

INSERT INTO groups (id, name, invite_code, created_at)
VALUES ('99a00000-0000-0000-0000-000000000001', 'Group I run alone', 'SEEDDEL1', now()),
       ('99a00000-0000-0000-0000-000000000002', 'Group I only joined', 'SEEDDEL2', now()),
       ('99a00000-0000-0000-0000-000000000003', 'Group the leader runs', 'SEEDDEL3', now());

INSERT INTO group_members (group_id, user_id, role, joined_at)
VALUES ('99a00000-0000-0000-0000-000000000001', '99e00000-0000-0000-0000-000000000001', 'OWNER', now()),
       ('99a00000-0000-0000-0000-000000000002', '99e00000-0000-0000-0000-000000000002', 'OWNER', now()),
       ('99a00000-0000-0000-0000-000000000002', '99e00000-0000-0000-0000-000000000001', 'MEMBER', now()),
       ('99a00000-0000-0000-0000-000000000003', '99e00000-0000-0000-0000-000000000003', 'OWNER', now()),
       ('99a00000-0000-0000-0000-000000000003', '99e00000-0000-0000-0000-000000000002', 'MEMBER', now())
;

INSERT INTO group_leagues (group_id, league_api_id, season_year)
VALUES ('99a00000-0000-0000-0000-000000000001', 1001, 2026),
       ('99a00000-0000-0000-0000-000000000002', 1002, 2026)
;

INSERT INTO device_tokens (user_id, token, platform, created_at, last_seen_at)
VALUES ('99e00000-0000-0000-0000-000000000001', 'device-of-a-leaving-player', 'ANDROID', now(), now())
;

INSERT INTO notification_settings (user_id, match_goals, match_results, muted, updated_at)
VALUES ('99e00000-0000-0000-0000-000000000001', TRUE, FALSE, FALSE, now())
;
