INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (910031, 910031, 'Zone League', 'League', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, start_date, end_date, current)
OVERRIDING SYSTEM VALUE VALUES (910031, 910031, 2026, DATE '2026-01-01', DATE '2026-12-31', FALSE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO teams (id, api_id, name, code)
OVERRIDING SYSTEM VALUE VALUES (910031, 910031, 'Zone Home', 'ZHO'),
                               (910032, 910032, 'Zone Away', 'ZAW')
ON CONFLICT (id) DO NOTHING;

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, round, api_status, status,
                      created_at, updated_at)
OVERRIDING SYSTEM VALUE VALUES
    (910031, 910031, 910031, 910031, 910032, TIMESTAMPTZ '2026-07-06 23:30:00+00', 'Regular Season - 1', 'NS',
     'UPCOMING', now(), now())
ON CONFLICT (id) DO NOTHING;
