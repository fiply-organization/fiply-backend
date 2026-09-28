INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (970001, 970001, 'Stats League', 'League', 'Testland'),
                               (970002, 970002, 'Stats Cup', 'Cup', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, current)
OVERRIDING SYSTEM VALUE VALUES (970001, 970001, 2026, TRUE), (970002, 970002, 2026, FALSE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO teams (id, api_id, name)
OVERRIDING SYSTEM VALUE VALUES (970001, 970001, 'Stats Home FC'), (970002, 970002, 'Stats Away FC')
ON CONFLICT (id) DO NOTHING;

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status,
                      goals_home, goals_away, created_at, updated_at)
OVERRIDING SYSTEM VALUE VALUES
    (970101, 970101, 970001, 970001, 970002, now() - interval '3 days', 'FT', 'FINISHED', 2, 1, now(), now()),
    (970102, 970102, 970001, 970002, 970001, now() - interval '2 days', 'FT', 'FINISHED', 0, 0, now(), now()),
    (970201, 970201, 970002, 970001, 970002, now() - interval '1 day', 'FT', 'FINISHED', 1, 3, now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO users (id, login, email, role, status, points, created_at, updated_at)
VALUES ('97e00000-0000-0000-0000-000000000001', 'statsplayer', 'statsplayer@example.com',
        'USER', 'ACTIVE', 9, now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type,
                              predicted_home_goals, predicted_away_goals, predicted_player_api_id,
                              predicted_cards_bucket, result, outcome, global_points, max_points, created_at, updated_at,
                              kickoff_at)
VALUES
    (gen_random_uuid(), '97e00000-0000-0000-0000-000000000001', 'MATCH', 970101, 970001, 'EXACT_SCORE', 2, 1,
     NULL, NULL, 'WON', 'EXACT_HIT', 3, 4, now(), now(), now() - interval '3 days'),
    (gen_random_uuid(), '97e00000-0000-0000-0000-000000000001', 'MATCH', 970101, 970001, 'SCORER', NULL, NULL,
     940001, NULL, 'LOST', 'MISS', 0, 2, now(), now(), now() - interval '3 days'),
    (gen_random_uuid(), '97e00000-0000-0000-0000-000000000001', 'MATCH', 970102, 970001, 'CARDS', NULL, NULL,
     NULL, 'NONE', 'WON', 'HIT', 1, 1, now(), now(), now() - interval '2 days'),
    (gen_random_uuid(), '97e00000-0000-0000-0000-000000000001', 'MATCH', 970102, 970001, 'ASSIST', NULL, NULL,
     940002, NULL, 'VOID', 'VOID', 0, 0, now(), now(), now() - interval '2 days'),
    (gen_random_uuid(), '97e00000-0000-0000-0000-000000000001', 'MATCH', 970201, 970002, 'EXACT_SCORE', 1, 0,
     NULL, NULL, 'LOST', 'MISS', 0, 4, now(), now(), now() - interval '1 day'),
    (gen_random_uuid(), '97e00000-0000-0000-0000-000000000001', 'MATCH', 970201, 970002, 'SCORER', NULL, NULL,
     940003, NULL, 'PENDING', NULL, 0, 0, now(), now(), now() - interval '1 day')
ON CONFLICT DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, league_api_id, season_year, market_type,
                              predicted_team_api_id, result, outcome, global_points, max_points, created_at, updated_at)
VALUES (gen_random_uuid(), '97e00000-0000-0000-0000-000000000001', 'SEASON', 970001, 2026,
        'COMPETITION_WINNER', 970001, 'WON', 'HIT', 5, 5, now(), now())
ON CONFLICT DO NOTHING;
