INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (983001, 983001, 'Member League', 'League', 'Testland'),
                               (983002, 983002, 'Untracked League', 'League', 'Testland'),
                               (983011, 983011, 'Closed Picks League', 'League', 'Testland'),
                               (983012, 983012, 'Open Picks League', 'League', 'Testland'),
                               (983013, 983013, 'Other Group League', 'League', 'Testland'),
                               (983014, 983014, 'Finished Picks League', 'League', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, start_date, end_date, current)
OVERRIDING SYSTEM VALUE VALUES
    (983001, 983001, 2024, DATE '2024-08-01', DATE '2025-05-31', FALSE),
    (983002, 983002, 2024, DATE '2024-08-01', DATE '2025-05-31', FALSE),
    (983011, 983011, 2026, (now() - interval '1 day')::date, (now() + interval '300 days')::date, TRUE),
    (983012, 983012, 2026, (now() + interval '10 days')::date, (now() + interval '300 days')::date, TRUE),
    (983013, 983013, 2026, (now() - interval '1 day')::date, (now() + interval '300 days')::date, TRUE),
    (983014, 983014, 2025, DATE '2025-08-01', DATE '2026-05-31', FALSE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO teams (id, api_id, name, code, logo)
OVERRIDING SYSTEM VALUE VALUES (983001, 983001, 'Member Home FC', 'MHO', 'https://media.example/teams/983001.png'),
                               (983002, 983002, 'Member Away FC', 'MAW', 'https://media.example/teams/983002.png')
ON CONFLICT (id) DO NOTHING;

INSERT INTO standings (season_id, team_id, rank, group_label, played, win, draw, lose, goals_for, goals_against, goals_diff, points, zone, updated_at)
VALUES (983011, 983001, 1, 'Closed Picks League', 0, 0, 0, 0, 0, 0, 0, 0, 'NONE', now()),
       (983011, 983002, 2, 'Closed Picks League', 0, 0, 0, 0, 0, 0, 0, 0, 'RELEGATION', now()),
       (983012, 983001, 1, 'Open Picks League', 0, 0, 0, 0, 0, 0, 0, 0, 'NONE', now()),
       (983012, 983002, 2, 'Open Picks League', 0, 0, 0, 0, 0, 0, 0, 0, 'RELEGATION', now()),
       (983014, 983001, 1, 'Finished Picks League', 38, 25, 8, 5, 70, 30, 40, 83, 'NONE', now()),
       (983014, 983002, 2, 'Finished Picks League', 38, 5, 8, 25, 30, 70, -40, 23, 'RELEGATION', now())
ON CONFLICT DO NOTHING;

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status,
                      goals_home, goals_away, created_at, updated_at)
OVERRIDING SYSTEM VALUE VALUES
    (983101, 983101, 983001, 983001, 983002, TIMESTAMPTZ '2025-02-14 12:00:00+00', 'FT', 'FINISHED', 2, 1, now(), now()),
    (983102, 983102, 983001, 983002, 983001, TIMESTAMPTZ '2025-02-14 18:00:00+00', '1H', 'LIVE', 0, 0, now(), now()),
    (983103, 983103, 983001, 983001, 983002, TIMESTAMPTZ '2025-02-14 15:00:00+00', 'FT', 'FINISHED', 1, 1, now(), now()),
    (983104, 983104, 983001, 983002, 983001, TIMESTAMPTZ '2025-02-14 16:00:00+00', 'PST', 'POSTPONED', NULL, NULL, now(), now()),
    (983105, 983105, 983002, 983001, 983002, TIMESTAMPTZ '2025-02-14 14:00:00+00', 'FT', 'FINISHED', 0, 2, now(), now()),
    (983106, 983106, 983001, 983001, 983002, TIMESTAMPTZ '2025-02-20 12:00:00+00', 'FT', 'FINISHED', 3, 0, now(), now()),
    (983107, 983107, 983001, 983002, 983001, TIMESTAMPTZ '2025-02-22 12:00:00+00', 'FT', 'FINISHED', 1, 0, now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status, created_at, updated_at)
OVERRIDING SYSTEM VALUE VALUES
    (983111, 983111, 983011, 983001, 983002, (now() - interval '1 day')::date + interval '18 hours', 'FT', 'FINISHED', now(), now()),
    (983112, 983112, 983012, 983001, 983002, now() + interval '10 days', 'NS', 'UPCOMING', now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO users (id, login, email, role, status, points, created_at, updated_at)
VALUES ('9d000000-0000-0000-0000-000000000001', 'memberviewer', 'memberviewer@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('9d000000-0000-0000-0000-000000000002', 'membermate', 'membermate@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('9d000000-0000-0000-0000-000000000003', 'memberoutsider', 'memberoutsider@example.com', 'USER', 'ACTIVE', 0, now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO groups (id, name, invite_code, created_at)
VALUES ('9da00000-0000-0000-0000-000000000001', 'Member Group', 'SEEDMEM1', now()),
       ('9da00000-0000-0000-0000-000000000002', 'Outsider Group', 'SEEDMEM2', now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO group_members (group_id, user_id, role, joined_at)
VALUES ('9da00000-0000-0000-0000-000000000001', '9d000000-0000-0000-0000-000000000001', 'OWNER', now()),
       ('9da00000-0000-0000-0000-000000000001', '9d000000-0000-0000-0000-000000000002', 'MEMBER', now()),
       ('9da00000-0000-0000-0000-000000000002', '9d000000-0000-0000-0000-000000000001', 'OWNER', now()),
       ('9da00000-0000-0000-0000-000000000002', '9d000000-0000-0000-0000-000000000003', 'MEMBER', now())
ON CONFLICT DO NOTHING;

INSERT INTO group_leagues (group_id, league_api_id, season_year)
VALUES ('9da00000-0000-0000-0000-000000000001', 983001, 2024),
       ('9da00000-0000-0000-0000-000000000001', 983011, 2026),
       ('9da00000-0000-0000-0000-000000000001', 983012, 2026),
       ('9da00000-0000-0000-0000-000000000002', 983001, 2024),
       ('9da00000-0000-0000-0000-000000000002', 983013, 2026)
ON CONFLICT DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, fixture_season_year, bet_type,
                              predicted_home_goals, predicted_away_goals,
                              result, outcome, global_points, created_at, updated_at, kickoff_at)
VALUES
    ('9db00000-0000-0000-0000-000000000001', '9d000000-0000-0000-0000-000000000002', 'MATCH', 983101, 983001, 2024,
     'EXACT_SCORE', 2, 1, 'WON', 'EXACT_HIT', 4, now(), now(), TIMESTAMPTZ '2025-02-14 12:00:00+00'),
    ('9db00000-0000-0000-0000-000000000002', '9d000000-0000-0000-0000-000000000001', 'MATCH', 983101, 983001, 2024,
     'EXACT_SCORE', 1, 1, 'LOST', 'MISS', 0, now(), now(), TIMESTAMPTZ '2025-02-14 12:00:00+00'),
    ('9db00000-0000-0000-0000-000000000003', '9d000000-0000-0000-0000-000000000001', 'MATCH', 983102, 983001, 2024,
     'EXACT_SCORE', 0, 0, 'PENDING', NULL, 0, now(), now(), TIMESTAMPTZ '2025-02-14 18:00:00+00'),
    ('9db00000-0000-0000-0000-000000000004', '9d000000-0000-0000-0000-000000000002', 'MATCH', 983102, 983001, 2024,
     'EXACT_SCORE', 1, 0, 'PENDING', NULL, 0, now(), now(), TIMESTAMPTZ '2025-02-14 18:00:00+00'),
    ('9db00000-0000-0000-0000-000000000005', '9d000000-0000-0000-0000-000000000002', 'MATCH', 983104, 983001, 2024,
     'EXACT_SCORE', 2, 2, 'PENDING', NULL, 0, now(), now(), TIMESTAMPTZ '2025-02-14 16:00:00+00'),
    ('9db00000-0000-0000-0000-000000000006', '9d000000-0000-0000-0000-000000000002', 'MATCH', 983105, 983002, 2024,
     'EXACT_SCORE', 0, 2, 'WON', 'EXACT_HIT', 4, now(), now(), TIMESTAMPTZ '2025-02-14 14:00:00+00'),
    ('9db00000-0000-0000-0000-000000000007', '9d000000-0000-0000-0000-000000000002', 'MATCH', 983106, 983001, 2024,
     'EXACT_SCORE', 3, 0, 'WON', 'EXACT_HIT', 4, now(), now(), TIMESTAMPTZ '2025-02-20 12:00:00+00'),
    ('9db00000-0000-0000-0000-000000000008', '9d000000-0000-0000-0000-000000000003', 'MATCH', 983101, 983001, 2024,
     'EXACT_SCORE', 0, 0, 'LOST', 'MISS', 0, now(), now(), TIMESTAMPTZ '2025-02-14 12:00:00+00'),
    ('9db00000-0000-0000-0000-000000000009', '9d000000-0000-0000-0000-000000000001', 'MATCH', 983107, 983001, 2024,
     'EXACT_SCORE', 1, 0, 'WON', 'EXACT_HIT', 4, now(), now(), TIMESTAMPTZ '2025-02-22 12:00:00+00')
ON CONFLICT DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, league_api_id, season_year, market_type, predicted_team_api_id,
                              result, global_points, created_at, updated_at)
VALUES
    ('9db00000-0000-0000-0000-000000000011', '9d000000-0000-0000-0000-000000000002', 'SEASON', 983011, 2026,
     'COMPETITION_WINNER', 983001, 'PENDING', 0, now(), now()),
    ('9db00000-0000-0000-0000-000000000012', '9d000000-0000-0000-0000-000000000002', 'SEASON', 983012, 2026,
     'COMPETITION_WINNER', 983002, 'PENDING', 0, now(), now()),
    ('9db00000-0000-0000-0000-000000000013', '9d000000-0000-0000-0000-000000000001', 'SEASON', 983011, 2026,
     'COMPETITION_WINNER', 983002, 'PENDING', 0, now(), now())
ON CONFLICT DO NOTHING;

INSERT INTO group_leagues (group_id, league_api_id, season_year, finished_at)
VALUES ('9da00000-0000-0000-0000-000000000001', 983014, 2025, now() - interval '30 days')
ON CONFLICT DO NOTHING;

INSERT INTO season_market_results (league_api_id, season_year, market_type, winning_team_api_id, resolved_at)
VALUES (983014, 2025, 'COMPETITION_WINNER', 983001, now() - interval '30 days')
ON CONFLICT DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, league_api_id, season_year, market_type, predicted_team_api_id,
                              result, global_points, created_at, updated_at)
VALUES ('9db00000-0000-0000-0000-000000000014', '9d000000-0000-0000-0000-000000000002', 'SEASON', 983014, 2025,
        'COMPETITION_WINNER', 983001, 'WON', 10, now(), now())
ON CONFLICT DO NOTHING;
