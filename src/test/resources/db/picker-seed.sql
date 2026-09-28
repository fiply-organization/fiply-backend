INSERT INTO leagues (id, api_id, name, type, country_name)
OVERRIDING SYSTEM VALUE VALUES (910041, 910041, 'Picker League', 'League', 'Testland')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seasons (id, league_id, year, start_date, end_date, current)
OVERRIDING SYSTEM VALUE VALUES (910041, 910041, 2026, DATE '2026-08-01', DATE '2027-05-31', TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO teams (id, api_id, name, code)
OVERRIDING SYSTEM VALUE VALUES (910041, 910041, 'Picker FC', 'PFC')
ON CONFLICT (id) DO NOTHING;

INSERT INTO players (id, api_id, name, position)
OVERRIDING SYSTEM VALUE VALUES (910041, 910041, 'Keeper Busy', 'Goalkeeper'),
                               (910042, 910042, 'Keeper Wall', 'Goalkeeper'),
                               (910043, 910043, 'Back Solid', 'Defender'),
                               (910044, 910044, 'Forward Sharp', 'Attacker')
ON CONFLICT (id) DO NOTHING;

INSERT INTO player_statistics (season_id, team_id, player_id, position, minutes, goals, assists, clean_sheets, updated_at)
VALUES (910041, 910041, 910041, 'Goalkeeper', 900, NULL, NULL, 3, now()),
       (910041, 910041, 910042, 'Goalkeeper', 900, NULL, NULL, 7, now()),
       (910041, 910041, 910043, 'Defender', 900, 1, 2, 6, now()),
       (910041, 910041, 910044, 'Attacker', 900, 9, 1, 0, now())
ON CONFLICT DO NOTHING;
