-- Syntetyczny wolumen do pomiarów audytu. Tylko do bazy z Testcontainers, nigdy na produkcję.
-- 10 lig x 20 drużyn x 30 zawodników, 380 meczów na ligę (kolejka 19 = dziś w lidze 7, liga l przesunięta o l % 7 dni),
-- 10 000 graczy po 80 typów meczowych (800 000 wierszy), 2 000 grup po 5 osób,
-- po 5 znajomości na gracza, rangi sezonu 2026-AUTUMN.

INSERT INTO leagues (id, api_id, name, type, country_name, country_code)
OVERRIDING SYSTEM VALUE
SELECT 990000 + l, 990000 + l, 'Audit League ' || l, 'League', 'Auditland', 'AU'
FROM generate_series(1, 10) l;

INSERT INTO seasons (id, league_id, year, start_date, end_date, current)
OVERRIDING SYSTEM VALUE
SELECT 990000 + l, 990000 + l, 2026, DATE '2026-08-01', DATE '2027-05-31', TRUE
FROM generate_series(1, 10) l;

INSERT INTO seasons (id, league_id, year, start_date, end_date, current, history_synced_at)
OVERRIDING SYSTEM VALUE
SELECT 991000 + l, 990000 + l, 2025, DATE '2025-08-01', DATE '2026-05-31', FALSE, now()
FROM generate_series(1, 10) l;

INSERT INTO teams (id, api_id, name, code, logo)
OVERRIDING SYSTEM VALUE
SELECT 990000 + l * 100 + t, 990000 + l * 100 + t, 'Audit Team ' || l || '-' || t, 'T' || t, 'logo.png'
FROM generate_series(1, 10) l, generate_series(0, 19) t;

INSERT INTO players (id, api_id, name, position, shirt_number, photo, team_id)
OVERRIDING SYSTEM VALUE
SELECT 9000000 + (l * 100 + t) * 100 + p, 9000000 + (l * 100 + t) * 100 + p,
       'Player ' || l || '-' || t || '-' || p,
       CASE WHEN p = 0 THEN 'Goalkeeper' WHEN p < 8 THEN 'Defender' WHEN p < 18 THEN 'Midfielder' ELSE 'Attacker' END,
       p + 1, 'photo.png', 990000 + l * 100 + t
FROM generate_series(1, 10) l, generate_series(0, 19) t, generate_series(0, 29) p;

INSERT INTO squad_members (team_id, player_id, shirt_number)
SELECT team_id, id, shirt_number FROM players WHERE id >= 9000000;

INSERT INTO player_statistics (season_id, team_id, player_id, appearances, lineups, minutes, position, goals, assists,
                               clean_sheets, yellow_cards, red_cards, updated_at)
SELECT s.id, p.team_id, p.id, 10, 8, 700 + (p.id % 300), p.position, (p.id % 13), (p.id % 7),
       CASE WHEN p.position IN ('Goalkeeper', 'Defender') THEN (p.id % 5)::int ELSE 0 END, (p.id % 4), 0, now()
FROM players p
JOIN seasons s ON s.league_id = 990000 + ((p.team_id - 990000) / 100) AND s.id >= 990000
WHERE p.id >= 9000000;

INSERT INTO standings (season_id, team_id, rank, group_label, played, win, draw, lose, goals_for, goals_against,
                       goals_diff, points, form, zone, description, updated_at)
SELECT 990000 + l, 990000 + l * 100 + t, t + 1, 'Audit League ' || l, 18, 18 - t, 0, t, 40 - t, 10 + t, 30 - 2 * t,
       3 * (18 - t), 'WWDLW', CASE WHEN t >= 18 THEN 'RELEGATION' ELSE 'NONE' END,
       CASE WHEN t >= 18 THEN 'Relegation' ELSE NULL END, now()
FROM generate_series(1, 10) l, generate_series(0, 19) t;

INSERT INTO fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, round, api_status, status,
                      elapsed, goals_home, goals_away, fulltime_home, fulltime_away, winner_side,
                      finished_announced_at, created_at, updated_at)
OVERRIDING SYSTEM VALUE
SELECT 9900000 + l * 1000 + r * 10 + m, 9900000 + l * 1000 + r * 10 + m, 990000 + l,
       990000 + l * 100 + m, 990000 + l * 100 + 10 + ((m + r) % 10),
       date_trunc('day', now()) + make_interval(days => (r - 19) * 7 + (l % 7)) + interval '18 hours' + make_interval(mins => m * 15),
       'Regular Season - ' || (r + 1),
       CASE WHEN r < 19 THEN 'FT' ELSE 'NS' END,
       CASE WHEN r < 19 THEN 'FINISHED' ELSE 'UPCOMING' END,
       CASE WHEN r < 19 THEN 90 ELSE NULL END,
       CASE WHEN r < 19 THEN (m + r) % 4 ELSE NULL END,
       CASE WHEN r < 19 THEN (m * r) % 3 ELSE NULL END,
       CASE WHEN r < 19 THEN (m + r) % 4 ELSE NULL END,
       CASE WHEN r < 19 THEN (m * r) % 3 ELSE NULL END,
       NULL,
       CASE WHEN r < 19 THEN now() - make_interval(days => (19 - r) * 7 - (l % 7)) ELSE NULL END,
       now(), now()
FROM generate_series(1, 10) l, generate_series(0, 37) r, generate_series(0, 9) m;

INSERT INTO fixture_events (fixture_id, minute, team_api_id, player_api_id, player_name, assist_player_api_id,
                            assist_name, type, detail)
SELECT f.id, 10 + e * 12, t.api_id, 9000000 + (t.id - 990000) * 100 + 18 + e,
       'Scorer', NULL, NULL, 'Goal', 'Normal Goal'
FROM fixtures f
JOIN teams t ON t.id = f.home_team_id
CROSS JOIN generate_series(0, 2) e
WHERE f.status = 'FINISHED' AND f.id >= 9900000;

INSERT INTO fixture_events (fixture_id, minute, team_api_id, player_api_id, player_name, type, detail)
SELECT f.id, 30 + e * 20, t.api_id, NULL, 'Carded', 'Card', 'Yellow Card'
FROM fixtures f
JOIN teams t ON t.id = f.away_team_id
CROSS JOIN generate_series(0, 2) e
WHERE f.status = 'FINISHED' AND f.id >= 9900000;

INSERT INTO users (id, login, login_generated, email, role, status, points, created_at, updated_at)
SELECT ('a0000000-0000-0000-0000-' || lpad(to_hex(u), 12, '0'))::uuid, 'audit_' || u, FALSE,
       'audit_' || u || '@example.com', 'USER', 'ACTIVE', 0, now() - interval '200 days', now()
FROM generate_series(1, 10000) u;

INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, fixture_season_year,
                              kickoff_at, bet_type, predicted_home_goals, predicted_away_goals,
                              predicted_cards_bucket, result, outcome, global_points, max_points,
                              created_at, updated_at, settled_at)
SELECT gen_random_uuid(),
       ('a0000000-0000-0000-0000-' || lpad(to_hex(u), 12, '0'))::uuid,
       'MATCH', f.api_id, 990000 + (u % 10) + 1, 2026, f.kickoff_at, b.bet_type,
       CASE WHEN b.bet_type = 'EXACT_SCORE' THEN u % 4 END,
       CASE WHEN b.bet_type = 'EXACT_SCORE' THEN (u / 4) % 3 END,
       CASE WHEN b.bet_type = 'CARDS' THEN 'ONE_TO_FOUR' END,
       CASE WHEN f.status = 'FINISHED' THEN (CASE WHEN (u + f.api_id) % 3 = 0 THEN 'WON' ELSE 'LOST' END) ELSE 'PENDING' END,
       CASE WHEN f.status = 'FINISHED' THEN (CASE WHEN (u + f.api_id) % 3 = 0
            THEN (CASE WHEN b.bet_type = 'EXACT_SCORE' THEN 'WINNER_HIT' ELSE 'HIT' END) ELSE 'MISS' END) END,
       CASE WHEN f.status = 'FINISHED' AND (u + f.api_id) % 3 = 0 THEN (CASE WHEN b.bet_type = 'EXACT_SCORE' THEN 2 ELSE 1 END) ELSE 0 END,
       CASE WHEN f.status = 'FINISHED' THEN (CASE WHEN b.bet_type = 'EXACT_SCORE' THEN 4 ELSE 1 END) ELSE 0 END,
       f.kickoff_at - interval '1 day', now(),
       CASE WHEN f.status = 'FINISHED' THEN f.kickoff_at + interval '2 hours' END
FROM generate_series(1, 10000) u
JOIN fixtures f ON f.season_id = 990000 + (u % 10) + 1
               AND f.api_id % 1000 BETWEEN 160 AND 199
CROSS JOIN (VALUES ('EXACT_SCORE'), ('CARDS')) b(bet_type);

INSERT INTO groups (id, name, invite_code, created_at)
SELECT ('b0000000-0000-0000-0000-' || lpad(to_hex(g), 12, '0'))::uuid, 'Audit group ' || g,
       'AUD' || lpad(g::text, 5, '0'), now() - interval '100 days'
FROM generate_series(0, 1999) g;

INSERT INTO group_members (group_id, user_id, role, joined_at)
SELECT ('b0000000-0000-0000-0000-' || lpad(to_hex(g), 12, '0'))::uuid,
       ('a0000000-0000-0000-0000-' || lpad(to_hex(g * 5 + k + 1), 12, '0'))::uuid,
       CASE WHEN k = 0 THEN 'OWNER' ELSE 'MEMBER' END, now() - make_interval(days => 100 - k)
FROM generate_series(0, 1999) g, generate_series(0, 4) k;

INSERT INTO group_leagues (group_id, league_api_id, season_year)
SELECT ('b0000000-0000-0000-0000-' || lpad(to_hex(g), 12, '0'))::uuid, 990000 + (g % 10) + 1, 2026
FROM generate_series(0, 1999) g;

INSERT INTO friendships (id, inviter_id, invitee_id, created_at, accepted_at)
SELECT gen_random_uuid(),
       ('a0000000-0000-0000-0000-' || lpad(to_hex(u), 12, '0'))::uuid,
       ('a0000000-0000-0000-0000-' || lpad(to_hex(u + k), 12, '0'))::uuid,
       now() - interval '30 days', now() - interval '29 days'
FROM generate_series(1, 9995) u, generate_series(1, 5) k;

INSERT INTO rank_seasons (sport, season_key, starts_on, ends_on)
VALUES ('FOOTBALL', '2026-AUTUMN', DATE '2026-08-01', DATE '2027-01-01')
ON CONFLICT DO NOTHING;

INSERT INTO player_rank_seasons (user_id, sport, season_key, settled_count, tier, tier_index, bar, shield_left,
                                 bets_since_placement, accuracy, peak_tier, changed_at, last_settled_at, updated_at)
SELECT ('a0000000-0000-0000-0000-' || lpad(to_hex(u), 12, '0'))::uuid, 'FOOTBALL', '2026-AUTUMN', 60,
       (ARRAY['BRONZE_1','BRONZE_3','SILVER_2','GOLD_1','GOLD_5','PLATINUM_2','DIAMOND_1'])[1 + u % 7],
       (u % 7) * 3, (u % 100)::float, 0, 45, 0.3 + (u % 40) / 100.0, NULL, now() - interval '3 days',
       now() - interval '1 day', now()
FROM generate_series(1, 10000) u;

INSERT INTO rank_days (user_id, sport, season_key, day, tier, tier_index, bar, settled_count, accuracy)
SELECT ('a0000000-0000-0000-0000-' || lpad(to_hex(u), 12, '0'))::uuid, 'FOOTBALL', '2026-AUTUMN',
       current_date - d, (ARRAY['BRONZE_1','BRONZE_3','SILVER_2','GOLD_1','GOLD_5','PLATINUM_2','DIAMOND_1'])[1 + u % 7],
       (u % 7) * 3, (u % 100)::float, 60 - d, 0.35
FROM generate_series(1, 10000) u, generate_series(0, 13) d;

-- audit_16 należy dodatkowo do 10 innych grup (różne ligi), żeby zmierzyć listę grup z pozycjami.
INSERT INTO group_members (group_id, user_id, role, joined_at)
SELECT ('b0000000-0000-0000-0000-' || lpad(to_hex(g), 12, '0'))::uuid,
       'a0000000-0000-0000-0000-000000000010'::uuid, 'MEMBER', now() - interval '10 days'
FROM generate_series(100, 109) g
ON CONFLICT DO NOTHING;

-- Gracz audit_16 dodatkowo typuje kolejki 9..15 w ligach 1..7, czyli ~49 różnych dni z rozliczonym typem,
-- żeby zmierzyć przeliczenie rangi dla kogoś, kto gra cały sezon.
INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, fixture_season_year,
                              kickoff_at, bet_type, predicted_home_goals, predicted_away_goals, result, outcome,
                              global_points, max_points, created_at, updated_at, settled_at)
SELECT gen_random_uuid(), 'a0000000-0000-0000-0000-000000000010'::uuid, 'MATCH', f.api_id,
       990000 + ((f.api_id - 9900000) / 1000), 2026, f.kickoff_at, 'EXACT_SCORE', 1, 0,
       CASE WHEN f.api_id % 3 = 0 THEN 'WON' ELSE 'LOST' END,
       CASE WHEN f.api_id % 3 = 0 THEN 'WINNER_HIT' ELSE 'MISS' END,
       CASE WHEN f.api_id % 3 = 0 THEN 2 ELSE 0 END, 4, f.kickoff_at - interval '1 day', now(),
       f.kickoff_at + interval '2 hours'
FROM fixtures f
WHERE f.id >= 9900000 AND f.status = 'FINISHED'
  AND (f.api_id - 9900000) / 1000 BETWEEN 1 AND 7
  AND f.api_id % 1000 BETWEEN 90 AND 159
ON CONFLICT DO NOTHING;

ANALYZE;
