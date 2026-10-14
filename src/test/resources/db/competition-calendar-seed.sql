INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (947001, 947001, 'Calendar Upcoming', 'League', 'Testland'),
                               (947002, 947002, 'Calendar Running', 'League', 'Testland'),
                               (947003, 947003, 'Calendar Done', 'League', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, start_date, end_date, current)
OVERRIDING SYSTEM VALUE VALUES (947001, 947001, 2026, NULL, NULL, TRUE),
                               (947002, 947002, 2026, NULL, NULL, TRUE),
                               (947003, 947003, 2025, NULL, NULL, FALSE),
                               (947004, 947003, 2026, NULL, NULL, TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO teams (id, api_id, name, code, logo)
OVERRIDING SYSTEM VALUE VALUES (947001, 947001, 'Calendar Home', 'CHO', NULL),
                               (947002, 947002, 'Calendar Away', 'CAW', NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status, created_at, updated_at)
OVERRIDING SYSTEM VALUE VALUES
    (947001, 947001, 947001, 947001, 947002, now() + interval '10 days', 'NS', 'UPCOMING', now(), now()),
    (947002, 947002, 947002, 947001, 947002, now() - interval '10 days', 'FT', 'FINISHED', now(), now()),
    (947003, 947003, 947002, 947002, 947001, now() + interval '5 days', 'NS', 'UPCOMING', now(), now()),
    (947004, 947004, 947003, 947001, 947002, now() - interval '400 days', 'FT', 'FINISHED', now(), now()),
    (947005, 947005, 947003, 947002, 947001, now() - interval '300 days', 'CANC', 'CANCELLED', now(), now())
ON CONFLICT (id) DO NOTHING;
