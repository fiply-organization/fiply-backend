INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (910001, 910001, 'Season League', 'League', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, start_date, end_date, current)
OVERRIDING SYSTEM VALUE VALUES (910001, 910001, 2026, (now() + interval '10 days')::date, (now() + interval '300 days')::date, TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO teams (id, api_id, name, code, logo)
OVERRIDING SYSTEM VALUE VALUES (910001, 910001, 'Champion FC', 'CHA', 'https://media.example/teams/910001.png'),
                               (910002, 910002, 'Doomed FC', 'DOO', 'https://media.example/teams/910002.png'),
                               (910003, 910003, 'Surprise FC', 'SUR', 'https://media.example/teams/910003.png')
ON CONFLICT (id) DO NOTHING;

INSERT INTO players (id, api_id, team_id, name, position, photo)
OVERRIDING SYSTEM VALUE VALUES (910001, 910001, 910001, 'Top Scorer', 'Attacker', 'https://media.example/players/910001.png')
ON CONFLICT (id) DO NOTHING;

INSERT INTO squad_members (team_id, player_id)
SELECT 910001, 910001
WHERE NOT EXISTS (SELECT 1 FROM squad_members WHERE team_id = 910001 AND player_id = 910001);

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status, created_at, updated_at)
OVERRIDING SYSTEM VALUE VALUES (910001, 900001, 910001, 910001, 910002, now() + interval '7 days', 'NS', 'UPCOMING', now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO standings (season_id, team_id, rank, group_label, played, win, draw, lose, goals_for, goals_against, goals_diff, points, zone, updated_at)
VALUES (910001, 910001, 1, 'Season League', 0, 0, 0, 0, 0, 0, 0, 0, 'NONE', now()),
       (910001, 910002, 2, 'Season League', 0, 0, 0, 0, 0, 0, 0, 0, 'RELEGATION', now())
ON CONFLICT DO NOTHING;

INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (910002, 910002, 'Season Cup', 'Cup', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, start_date, end_date, current)
OVERRIDING SYSTEM VALUE VALUES (910002, 910002, 2026, (now() + interval '10 days')::date, (now() + interval '300 days')::date, TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, round, api_status, status, created_at, updated_at)
OVERRIDING SYSTEM VALUE VALUES (910002, 900002, 910002, 910001, 910002, now() + interval '20 days', 'Final', 'NS', 'UPCOMING', now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO player_statistics (season_id, team_id, player_id, appearances, lineups, minutes, goals, assists, goals_conceded, saves, clean_sheets, yellow_cards, red_cards, updated_at)
VALUES (910001, 910001, 910001, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, now())
ON CONFLICT DO NOTHING;

INSERT INTO users (id, login, email, role, status, points, created_at, updated_at)
VALUES ('91e00000-0000-0000-0000-000000000001', 'seasonpicker', 'seasonpicker@example.com', 'USER', 'ACTIVE', 0, now(), now())
ON CONFLICT (id) DO NOTHING;
