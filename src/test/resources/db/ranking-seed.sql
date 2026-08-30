INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (930001, 930001, 'Ranking League', 'League', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, current)
OVERRIDING SYSTEM VALUE VALUES (930001, 930001, 2026, TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO teams (id, api_id, name)
OVERRIDING SYSTEM VALUE VALUES (930001, 930001, 'Home FC'), (930002, 930002, 'Away FC')
ON CONFLICT (id) DO NOTHING;

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status, goals_home, goals_away, fulltime_home, fulltime_away, created_at, updated_at)
OVERRIDING SYSTEM VALUE VALUES (930001, 920001, 930001, 930001, 930002, now() - interval '3 hours', 'FT', 'FINISHED', 3, 1, 3, 1, now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO users (id, login, email, avatar_url, role, status, points, created_at, updated_at)
VALUES ('93e00000-0000-0000-0000-000000000001', 'karol',  'karol@example.com',  NULL,          'USER', 'ACTIVE', 0, now(), now()),
       ('93e00000-0000-0000-0000-000000000002', 'patryk', 'patryk@example.com', 'patryk.png',  'USER', 'ACTIVE', 0, now(), now()),
       ('93e00000-0000-0000-0000-000000000003', 'obcy',   'obcy@example.com',   NULL,          'USER', 'ACTIVE', 0, now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO groups (id, name, invite_code, created_at)
VALUES ('93600000-0000-0000-0000-000000000001', 'Ekipa z pracy', 'SEED-RNK1', now()),
       ('93600000-0000-0000-0000-000000000002', 'Obcy klub', 'SEED-RNK2', now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO group_members (group_id, user_id, role, joined_at)
VALUES ('93600000-0000-0000-0000-000000000001', '93e00000-0000-0000-0000-000000000001', 'OWNER',  now()),
       ('93600000-0000-0000-0000-000000000001', '93e00000-0000-0000-0000-000000000002', 'MEMBER', now()),
       ('93600000-0000-0000-0000-000000000002', '93e00000-0000-0000-0000-000000000003', 'OWNER',  now())
ON CONFLICT DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type, predicted_home_goals, predicted_away_goals, result, outcome, global_points, created_at, updated_at, kickoff_at)
VALUES ('93e00000-0000-0000-0000-0000000000a1', '93e00000-0000-0000-0000-000000000001', 'MATCH', 920001, 930001, 'EXACT_SCORE', 1, 1, 'LOST', 'MISS',      0, now(), now(), now() - interval '3 hours'),
       ('93e00000-0000-0000-0000-0000000000a2', '93e00000-0000-0000-0000-000000000002', 'MATCH', 920001, 930001, 'EXACT_SCORE', 3, 1, 'WON',  'EXACT_HIT', 3, now(), now(), now() - interval '3 hours'),
       ('93e00000-0000-0000-0000-0000000000a3', '93e00000-0000-0000-0000-000000000003', 'MATCH', 920001, 930001, 'EXACT_SCORE', 3, 1, 'WON',  'EXACT_HIT', 3, now(), now(), now() - interval '3 hours')
ON CONFLICT DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type, predicted_cards_bucket, result, outcome, global_points, created_at, updated_at, kickoff_at)
VALUES ('93e00000-0000-0000-0000-0000000000b2', '93e00000-0000-0000-0000-000000000002', 'MATCH', 920001, 930001, 'CARDS', 'NONE', 'WON', 'HIT', 1, now(), now(), now() - interval '3 hours')
ON CONFLICT DO NOTHING;
