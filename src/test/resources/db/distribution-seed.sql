INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (960001, 960001, 'Distribution League', 'League', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, current)
OVERRIDING SYSTEM VALUE VALUES (960001, 960001, 2026, TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO teams (id, api_id, name)
OVERRIDING SYSTEM VALUE VALUES (960001, 960001, 'Home FC'), (960002, 960002, 'Away FC')
ON CONFLICT (id) DO NOTHING;

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status, goals_home, goals_away, created_at, updated_at)
OVERRIDING SYSTEM VALUE VALUES (960001, 950001, 960001, 960001, 960002, now() - interval '30 minutes', '2H', 'LIVE', 1, 0, now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO fixture_events (id, fixture_id, minute, team_api_id, player_api_id, player_name, assist_player_api_id, assist_name, type, detail)
OVERRIDING SYSTEM VALUE VALUES (960001, 960001, 12, 960001, 940002, 'Second Choice', 940003, 'The Assistant', 'Goal', 'Normal Goal')
ON CONFLICT (id) DO NOTHING;

INSERT INTO users (id, login, email, role, status, points, created_at, updated_at)
SELECT ('96e00000-0000-0000-0000-0000000000' || lpad(n::text, 2, '0'))::uuid,
       'dist' || n, 'dist' || n || '@example.com', 'USER', 'ACTIVE', 0, now(), now()
FROM generate_series(1, 10) AS n
ON CONFLICT (id) DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type, predicted_home_goals, predicted_away_goals, result, global_points, created_at, updated_at, kickoff_at)
SELECT gen_random_uuid(),
       ('96e00000-0000-0000-0000-0000000000' || lpad(n::text, 2, '0'))::uuid,
       'MATCH', 950001, 960001, 'EXACT_SCORE',
       CASE WHEN n <= 5 THEN 3 WHEN n <= 8 THEN 2 ELSE 1 END,
       CASE WHEN n <= 5 THEN 1 WHEN n <= 8 THEN 1 ELSE 0 END,
       'PENDING', 0, now(), now(), now() - interval '30 minutes'
FROM generate_series(1, 10) AS n
ON CONFLICT DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type, predicted_player_api_id, result, global_points, created_at, updated_at, kickoff_at)
SELECT gen_random_uuid(),
       ('96e00000-0000-0000-0000-0000000000' || lpad(n::text, 2, '0'))::uuid,
       'MATCH', 950001, 960001, 'SCORER',
       CASE WHEN n <= 6 THEN 940001 WHEN n <= 9 THEN 940002 ELSE 940004 END,
       'PENDING', 0, now(), now(), now() - interval '30 minutes'
FROM generate_series(1, 10) AS n
ON CONFLICT DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type, predicted_cards_bucket, result, global_points, created_at, updated_at, kickoff_at)
SELECT gen_random_uuid(),
       ('96e00000-0000-0000-0000-0000000000' || lpad(n::text, 2, '0'))::uuid,
       'MATCH', 950001, 960001, 'CARDS',
       CASE WHEN n <= 7 THEN 'ONE_TO_FOUR' ELSE 'NONE' END,
       'PENDING', 0, now(), now(), now() - interval '30 minutes'
FROM generate_series(1, 10) AS n
ON CONFLICT DO NOTHING;
