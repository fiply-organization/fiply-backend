INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (910051, 910051, 'History League', 'League', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, start_date, end_date, current, history_synced_at)
OVERRIDING SYSTEM VALUE VALUES (910051, 910051, 2026, DATE '2026-08-01', DATE '2027-05-31', TRUE, NULL),
                               (910052, 910051, 2025, DATE '2025-08-01', DATE '2026-05-31', FALSE, now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO teams (id, api_id, name, code)
OVERRIDING SYSTEM VALUE VALUES (910051, 910051, 'Alpha FC', 'ALP'),
                               (910052, 910052, 'Beta FC', 'BET'),
                               (910053, 910053, 'Gamma FC', 'GAM')
ON CONFLICT (id) DO NOTHING;

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status, round,
                      created_at, updated_at)
OVERRIDING SYSTEM VALUE VALUES
    (910051, 910051, 910051, 910051, 910053, TIMESTAMPTZ '2026-08-08 18:00:00+00', 'NS', 'UPCOMING',
     'Regular Season - 1', now(), now()),
    (910052, 910052, 910051, 910052, 910051, TIMESTAMPTZ '2026-08-15 18:00:00+00', 'NS', 'UPCOMING',
     'Regular Season - 2', now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO standings (season_id, team_id, rank, played, win, draw, lose, goals_for, goals_against, goals_diff,
                       points, zone, updated_at)
VALUES (910052, 910051, 1, 38, 28, 5, 5, 80, 30, 50, 89, 'NONE', now()),
       (910052, 910052, 3, 38, 20, 8, 10, 60, 40, 20, 68, 'NONE', now())
ON CONFLICT DO NOTHING;

INSERT INTO players (id, api_id, name, position)
OVERRIDING SYSTEM VALUE VALUES (910051, 910051, 'Old Hand', 'Attacker'),
                               (910052, 910052, 'Early Bird', 'Attacker'),
                               (910053, 910053, 'Fresh Face', 'Attacker')
ON CONFLICT (id) DO NOTHING;

INSERT INTO player_statistics (season_id, team_id, player_id, position, minutes, goals, assists, clean_sheets,
                               updated_at)
VALUES (910051, 910051, 910051, 'Attacker', 0, 0, 0, 0, now()),
       (910051, 910052, 910052, 'Attacker', 90, 2, 0, 0, now()),
       (910051, 910053, 910053, 'Attacker', 0, 0, 0, 0, now()),
       (910052, 910051, 910051, 'Attacker', 3000, 20, 4, 0, now()),
       (910052, 910052, 910052, 'Attacker', 2000, 5, 1, 0, now())
ON CONFLICT DO NOTHING;
