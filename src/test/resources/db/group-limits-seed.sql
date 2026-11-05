INSERT INTO users (id, login, email, role, status, points, created_at, updated_at)
VALUES ('a1e00000-0000-0000-0000-000000000001', 'limits1', 'limits1@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('a1e00000-0000-0000-0000-000000000002', 'limits2', 'limits2@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('a1e00000-0000-0000-0000-000000000003', 'limits3', 'limits3@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('a1e00000-0000-0000-0000-000000000004', 'limits4', 'limits4@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('a1e00000-0000-0000-0000-000000000005', 'limits5', 'limits5@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('a1e00000-0000-0000-0000-000000000006', 'limits6', 'limits6@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('a1e00000-0000-0000-0000-000000000007', 'limits7', 'limits7@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('a1e00000-0000-0000-0000-000000000008', 'limits8', 'limits8@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('a1e00000-0000-0000-0000-000000000009', 'limits9', 'limits9@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('a1e00000-0000-0000-0000-000000000010', 'limits10', 'limits10@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('a1e00000-0000-0000-0000-000000000011', 'limits11', 'limits11@example.com', 'USER', 'ACTIVE', 0, now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (979001, 979001, 'Limit League A', 'League', 'Testland'),
                               (979002, 979002, 'Limit League B', 'League', 'Testland'),
                               (979003, 979003, 'Limit League C', 'League', 'Testland'),
                               (979004, 979004, 'Limit League D', 'League', 'Testland'),
                               (979005, 979005, 'Limit League Finished', 'League', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, start_date, end_date, current)
OVERRIDING SYSTEM VALUE VALUES
    (979001, 979001, 2026, (now() + interval '10 days')::date, (now() + interval '200 days')::date, TRUE),
    (979002, 979002, 2026, (now() + interval '10 days')::date, (now() + interval '200 days')::date, TRUE),
    (979003, 979003, 2026, (now() + interval '10 days')::date, (now() + interval '200 days')::date, TRUE),
    (979004, 979004, 2026, (now() + interval '10 days')::date, (now() + interval '200 days')::date, TRUE),
    (979005, 979005, 2025, (now() - interval '300 days')::date, (now() - interval '10 days')::date, TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO teams (id, api_id, name)
OVERRIDING SYSTEM VALUE VALUES (979001, 979001, 'Limit Home'), (979002, 979002, 'Limit Away')
ON CONFLICT (id) DO NOTHING;

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, round, api_status, status,
                      goals_home, goals_away, created_at, updated_at)
OVERRIDING SYSTEM VALUE VALUES
    (979501, 979501, 979005, 979001, 979002, now() - interval '20 days', 'Regular Season - 38', 'FT', 'FINISHED', 1, 1, now(), now())
ON CONFLICT (id) DO NOTHING;
