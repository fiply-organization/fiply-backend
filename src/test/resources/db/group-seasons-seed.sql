INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (975001, 975001, 'Season League A', 'League', 'Testland'),
                               (975002, 975002, 'Season League B', 'League', 'Testland'),
                               (975003, 975003, 'Finished League', 'League', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, start_date, end_date, current)
OVERRIDING SYSTEM VALUE VALUES
    (975001, 975001, 2026, (now() + interval '10 days')::date, (now() + interval '200 days')::date, TRUE),
    (975002, 975002, 2026, (now() + interval '12 days')::date, (now() + interval '210 days')::date, TRUE),
    (975003, 975003, 2025, (now() - interval '300 days')::date, (now() - interval '10 days')::date, TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO teams (id, api_id, name)
OVERRIDING SYSTEM VALUE VALUES (975001, 975001, 'Season Home'), (975002, 975002, 'Season Away')
ON CONFLICT (id) DO NOTHING;

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, round, api_status, status,
                      goals_home, goals_away, created_at, updated_at)
OVERRIDING SYSTEM VALUE VALUES
    (975101, 975101, 975001, 975001, 975002, now() + interval '10 days', 'Regular Season - 1', 'NS', 'UPCOMING', NULL, NULL, now(), now()),
    (975201, 975201, 975002, 975002, 975001, now() + interval '12 days', 'Regular Season - 1', 'NS', 'UPCOMING', NULL, NULL, now(), now()),
    (975301, 975301, 975003, 975001, 975002, now() - interval '20 days', 'Regular Season - 38', 'FT', 'FINISHED', 2, 0, now(), now())
ON CONFLICT (id) DO NOTHING;
