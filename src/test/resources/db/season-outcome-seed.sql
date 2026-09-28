INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (910011, 910011, 'Outcome League', 'League', 'Testland'),
                               (910012, 910012, 'Outcome Cup', 'Cup', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, start_date, end_date, current)
OVERRIDING SYSTEM VALUE VALUES (910011, 910011, 2025, DATE '2024-08-01', DATE '2025-05-31', FALSE),
                               (910012, 910012, 2025, DATE '2025-01-10', DATE '2025-06-30', FALSE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO teams (id, api_id, name, code)
OVERRIDING SYSTEM VALUE VALUES (910011, 910011, 'Outcome Winner', 'OWN'),
                               (910012, 910012, 'Outcome Loser', 'OLO'),
                               (910013, 910013, 'Outcome Second', 'OSE')
ON CONFLICT (id) DO NOTHING;

INSERT INTO standings (season_id, team_id, rank, group_label, played, win, draw, lose, goals_for, goals_against, goals_diff, points, zone, updated_at)
VALUES (910011, 910011, 1, 'Outcome League', 30, 20, 5, 5, 60, 30, 30, 65, 'CHAMPIONS_LEAGUE', now()),
       (910011, 910013, 2, 'Outcome League', 30, 18, 5, 7, 55, 33, 22, 59, 'CHAMPIONS_LEAGUE', now()),
       (910011, 910012, 3, 'Outcome League', 30, 5, 5, 20, 30, 60, -30, 20, 'RELEGATION', now())
ON CONFLICT DO NOTHING;

INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (910013, 910013, 'Outcome Drop League', 'League', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, start_date, end_date, current)
OVERRIDING SYSTEM VALUE VALUES (910013, 910013, 2025, DATE '2024-08-01', DATE '2025-05-31', FALSE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO teams (id, api_id, name, code)
OVERRIDING SYSTEM VALUE VALUES (910014, 910014, 'Outcome Play-off', 'OPO'),
                               (910015, 910015, 'Outcome Down One', 'OD1'),
                               (910016, 910016, 'Outcome Down Two', 'OD2')
ON CONFLICT (id) DO NOTHING;

INSERT INTO standings (season_id, team_id, rank, group_label, played, win, draw, lose, goals_for, goals_against, goals_diff, points, zone, description, updated_at)
VALUES (910013, 910011, 1, 'Outcome Drop League', 30, 20, 5, 5, 60, 30, 30, 65, 'CHAMPIONS_LEAGUE', 'Promotion - Champions League (Group Stage)', now()),
       (910013, 910014, 2, 'Outcome Drop League', 30, 8, 5, 17, 35, 50, -15, 29, 'RELEGATION', 'Outcome Drop League (Relegation)', now()),
       (910013, 910015, 3, 'Outcome Drop League', 30, 6, 5, 19, 30, 55, -25, 23, 'RELEGATION', 'Relegation - Second Division', now()),
       (910013, 910016, 4, 'Outcome Drop League', 30, 5, 5, 20, 28, 60, -32, 20, 'RELEGATION', 'Relegation - Second Division', now())
ON CONFLICT DO NOTHING;

INSERT INTO players (id, api_id, name, position)
OVERRIDING SYSTEM VALUE VALUES (910021, 910021, 'Level Striker One', 'Attacker'),
                               (910022, 910022, 'Level Striker Two', 'Attacker'),
                               (910023, 910023, 'One Short', 'Attacker'),
                               (910024, 910024, 'Moved Midway', 'Midfielder')
ON CONFLICT (id) DO NOTHING;

INSERT INTO player_statistics (season_id, team_id, player_id, minutes, goals, assists, updated_at)
VALUES (910013, 910011, 910021, 2700, 18, 4, now()),
       (910013, 910015, 910022, 1900, 18, 3, now()),
       (910013, 910016, 910023, 2400, 17, 9, now()),
       (910013, 910014, 910024, 1200, 2, 5, now()),
       (910013, 910016, 910024, 1100, 1, 4, now())
ON CONFLICT DO NOTHING;

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, round, api_status, status,
                      goals_home, goals_away, fulltime_home, fulltime_away, winner_side, created_at, updated_at)
OVERRIDING SYSTEM VALUE VALUES
    (910011, 900011, 910012, 910011, 910012, TIMESTAMPTZ '2025-06-25 19:00:00+00', 'Semi-finals', 'FT', 'FINISHED',
     3, 0, 3, 0, 'HOME', now(), now()),
    (910012, 900012, 910012, 910011, 910012, TIMESTAMPTZ '2025-06-30 19:00:00+00', 'Final', 'PEN', 'FINISHED',
     1, 1, 1, 1, 'AWAY', now(), now())
ON CONFLICT (id) DO NOTHING;
