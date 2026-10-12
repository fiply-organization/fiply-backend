INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (973001, 973001, 'History League', 'League', 'Testland'),
                               (973002, 973002, 'History Cup', 'Cup', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, current)
OVERRIDING SYSTEM VALUE VALUES (973001, 973001, 2026, FALSE), (973002, 973002, 2026, FALSE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO teams (id, api_id, name)
OVERRIDING SYSTEM VALUE VALUES (973001, 973001, 'History Home FC'), (973002, 973002, 'History Away FC')
ON CONFLICT (id) DO NOTHING;

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status,
                      goals_home, goals_away, created_at, updated_at)
OVERRIDING SYSTEM VALUE VALUES
    (973101, 973101, 973001, 973001, 973002, now() - interval '3 days', 'FT', 'FINISHED', 2, 1, now(), now()),
    (973102, 973102, 973001, 973002, 973001, now() - interval '2 days', 'FT', 'FINISHED', 0, 0, now(), now()),
    (973201, 973201, 973002, 973001, 973002, now() - interval '1 day', 'FT', 'FINISHED', 1, 3, now(), now()),
    (973301, 973301, 973001, 973001, 973002, now() + interval '2 days', 'NS', 'UPCOMING', NULL, NULL, now(), now()),
    (973103, 973103, 973001, 973002, 973001, now() - interval '4 days', 'FT', 'FINISHED', 3, 3, now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO users (id, login, email, role, status, points, created_at, updated_at)
VALUES ('9c000000-0000-0000-0000-000000000001', 'historyviewer', 'historyviewer@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('9c000000-0000-0000-0000-000000000002', 'historypeer', 'historypeer@example.com', 'USER', 'ACTIVE', 4, now(), now()),
       ('9c000000-0000-0000-0000-000000000003', 'historystranger', 'historystranger@example.com', 'USER', 'ACTIVE', 0, now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO groups (id, name, invite_code, created_at)
VALUES ('9ca00000-0000-0000-0000-000000000001', 'History Group', 'SEEDHIS1', now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO group_members (group_id, user_id, role, joined_at)
VALUES ('9ca00000-0000-0000-0000-000000000001', '9c000000-0000-0000-0000-000000000001', 'OWNER', now()),
       ('9ca00000-0000-0000-0000-000000000001', '9c000000-0000-0000-0000-000000000002', 'MEMBER', now())
ON CONFLICT DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, fixture_season_year, bet_type,
                              predicted_home_goals, predicted_away_goals, predicted_cards_bucket,
                              result, outcome, global_points, created_at, updated_at, kickoff_at)
VALUES
    ('9cb00000-0000-0000-0000-000000000001', '9c000000-0000-0000-0000-000000000002', 'MATCH', 973101, 973001, 2026,
     'EXACT_SCORE', 2, 1, NULL, 'WON', 'EXACT_HIT', 4, now(), now(), now() - interval '3 days'),
    ('9cb00000-0000-0000-0000-000000000002', '9c000000-0000-0000-0000-000000000002', 'MATCH', 973102, 973001, 2026,
     'CARDS', NULL, NULL, 'NONE', 'LOST', 'MISS', 0, now(), now(), now() - interval '2 days'),
    ('9cb00000-0000-0000-0000-000000000003', '9c000000-0000-0000-0000-000000000002', 'MATCH', 973201, 973002, 2026,
     'EXACT_SCORE', 1, 0, NULL, 'LOST', 'MISS', 0, now(), now(), now() - interval '1 day'),
    ('9cb00000-0000-0000-0000-000000000004', '9c000000-0000-0000-0000-000000000002', 'MATCH', 973301, 973001, 2026,
     'EXACT_SCORE', 3, 0, NULL, 'PENDING', NULL, 0, now(), now(), now() + interval '2 days'),
    ('9cb00000-0000-0000-0000-000000000005', '9c000000-0000-0000-0000-000000000001', 'MATCH', 973101, 973001, 2026,
     'EXACT_SCORE', 1, 1, NULL, 'LOST', 'MISS', 0, now(), now(), now() - interval '3 days')
ON CONFLICT DO NOTHING;
