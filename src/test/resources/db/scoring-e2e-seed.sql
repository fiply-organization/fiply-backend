INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (990001, 990001, 'E2E League', 'League', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, current)
OVERRIDING SYSTEM VALUE VALUES (990001, 990001, 2026, TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO teams (id, api_id, name)
OVERRIDING SYSTEM VALUE VALUES (990001, 990001, 'Home FC'), (990002, 990002, 'Away FC')
ON CONFLICT (id) DO NOTHING;

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status, goals_home, goals_away, fulltime_home, fulltime_away, created_at, updated_at)
OVERRIDING SYSTEM VALUE VALUES (990001, 980001, 990001, 990001, 990002, now(), 'FT', 'FINISHED', 2, 1, 2, 1, now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO fixture_events (id, fixture_id, minute, team_api_id, player_api_id, player_name, type, detail)
OVERRIDING SYSTEM VALUE VALUES (990001, 990001, 20, 990001, 970001, 'Scorer One', 'Goal', 'Normal Goal')
ON CONFLICT (id) DO NOTHING;

INSERT INTO users (id, login, email, role, status, points, created_at, updated_at)
VALUES ('e2e00000-0000-0000-0000-000000000001', 'e2escoring', 'e2escoring@example.com', 'USER', 'ACTIVE', 0, now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type, predicted_home_goals, predicted_away_goals, result, global_points, created_at, updated_at, kickoff_at)
VALUES ('e2e00000-0000-0000-0000-0000000000a1', 'e2e00000-0000-0000-0000-000000000001', 'MATCH', 980001, 990001, 'EXACT_SCORE', 2, 1, 'PENDING', 0, now(), now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type, predicted_player_api_id, result, global_points, created_at, updated_at, kickoff_at)
VALUES ('e2e00000-0000-0000-0000-0000000000a2', 'e2e00000-0000-0000-0000-000000000001', 'MATCH', 980001, 990001, 'SCORER', 970001, 'PENDING', 0, now(), now(), now())
ON CONFLICT (id) DO NOTHING;
