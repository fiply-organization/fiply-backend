INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (974001, 974001, 'Running League', 'League', 'Testland'),
                               (974002, 974002, 'Waiting League', 'League', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, start_date, end_date, current)
OVERRIDING SYSTEM VALUE VALUES (974001, 974001, 2026, (now() - interval '30 days')::date, (now() + interval '200 days')::date, TRUE),
                               (974002, 974002, 2026, (now() + interval '30 days')::date, (now() + interval '250 days')::date, TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO teams (id, api_id, name)
OVERRIDING SYSTEM VALUE VALUES (974001, 974001, 'Running Home'), (974002, 974002, 'Running Away')
ON CONFLICT (id) DO NOTHING;

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, round, api_status, status,
                      goals_home, goals_away, created_at, updated_at)
OVERRIDING SYSTEM VALUE VALUES
    (974101, 974101, 974001, 974001, 974002, now() - interval '30 days', 'Regular Season - 1', 'FT', 'FINISHED', 1, 0, now(), now()),
    (974102, 974102, 974001, 974002, 974001, now() + interval '3 days', 'Regular Season - 2', 'NS', 'UPCOMING', NULL, NULL, now(), now()),
    (974201, 974201, 974002, 974001, 974002, now() + interval '30 days', 'Regular Season - 1', 'NS', 'UPCOMING', NULL, NULL, now(), now())
ON CONFLICT (id) DO NOTHING;
