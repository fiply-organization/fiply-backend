\set ON_ERROR_STOP on
\pset footer off

BEGIN;

CREATE TEMP TABLE demo_players ON COMMIT DROP AS
SELECT md5('fiply-demo:' || p.login)::uuid AS id, p.*
FROM (VALUES
    ('jamie_k',    'review@fiply.app',               'EN', 0, 60, 'head-2', 'torso-1', 'eyes-1', 'nose-2', 'mouth-1', 'brows-2', 'none',    'hair-3',  'skin-2', 'hair-color-2', 'eye-color-3', 'shirt-4'),
    ('kasia_gol',  'kasia_gol@demo.fiply.invalid',  'PL', 6, 75, 'head-1', 'torso-2', 'eyes-2', 'nose-1', 'mouth-2', 'brows-1', 'none',    'hair-7',  'skin-1', 'hair-color-4', 'eye-color-1', 'shirt-2'),
    ('bartek92',   'bartek92@demo.fiply.invalid',   'PL', 4, 90, 'head-3', 'torso-1', 'eyes-1', 'nose-3', 'mouth-3', 'brows-3', 'beard-1', 'hair-1',  'skin-3', 'hair-color-1', 'eye-color-2', 'shirt-1'),
    ('ola.typuje', 'ola.typuje@demo.fiply.invalid', 'PL', 5, 50, 'head-2', 'torso-3', 'eyes-2', 'nose-1', 'mouth-1', 'brows-4', 'none',    'hair-9',  'skin-2', 'hair-color-3', 'eye-color-4', 'shirt-6'),
    ('mike_fc',    'mike_fc@demo.fiply.invalid',    'EN', 3, 45, 'head-1', 'torso-2', 'eyes-1', 'nose-2', 'mouth-2', 'brows-2', 'beard-2', 'hair-5',  'skin-4', 'hair-color-5', 'eye-color-5', 'shirt-3'),
    ('tom.r',      'tom.r@demo.fiply.invalid',      'EN', 2, 20, 'head-3', 'torso-3', 'eyes-2', 'nose-3', 'mouth-3', 'brows-1', 'none',    'hair-10', 'skin-1', 'hair-color-1', 'eye-color-2', 'shirt-5')
) AS p(login, email, language, skill, joined_days_ago, head, torso, eyes, nose, mouth, brows, beard, hair, skin,
       hair_color, eye_color, shirt);

CREATE TEMP TABLE demo_leagues ON COMMIT DROP AS
SELECT l.api_id AS league_api_id, s.year AS season_year, s.id AS season_id,
       row_number() OVER (ORDER BY array_position(ARRAY[39, 140, 106, 2, 135, 78, 61], l.api_id::int)) AS pick
FROM leagues l
JOIN seasons s ON s.league_id = l.id AND s.current
WHERE l.api_id = ANY (ARRAY[39, 140, 106, 2, 135, 78, 61])
  AND (SELECT count(*) FROM fixtures f
       WHERE f.season_id = s.id AND f.status = 'FINISHED' AND f.kickoff_at > now() - interval '30 days') >= 4
  AND EXISTS (SELECT 1 FROM fixtures f
              WHERE f.season_id = s.id AND f.status = 'UPCOMING' AND f.kickoff_at > now() + interval '3 hours')
ORDER BY pick
LIMIT 2;

DO $$
BEGIN
    IF (SELECT count(*) FROM demo_leagues) < 2 THEN
        RAISE EXCEPTION 'Need two of the preferred competitions with recent and upcoming matches, found %',
            (SELECT count(*) FROM demo_leagues);
    END IF;
END $$;

INSERT INTO users (id, login, login_generated, email, language, role, status, points, created_at, updated_at,
                   avatar_head, avatar_torso, avatar_eyes, avatar_nose, avatar_mouth, avatar_brows, avatar_beard,
                   avatar_hair, avatar_skin, avatar_hair_color, avatar_eye_color, avatar_shirt, demo)
SELECT id, login, false, email, language, 'USER', 'ACTIVE', 0,
       now() - make_interval(days => joined_days_ago), now(),
       head, torso, eyes, nose, mouth, brows, beard, hair, skin, hair_color, eye_color, shirt, true
FROM demo_players
ON CONFLICT (id) DO UPDATE SET demo = true;

CREATE TEMP TABLE demo_groups ON COMMIT DROP AS
SELECT md5('fiply-demo-group:' || g.name)::uuid AS id, g.name, md5('fiply-demo:' || g.owner)::uuid AS owner_id,
       g.members, g.leagues, g.created_days_ago
FROM (VALUES
    ('Office League', 'kasia_gol', ARRAY['jamie_k', 'bartek92', 'ola.typuje', 'mike_fc'], ARRAY[1], 40),
    ('Sunday Crew',   'bartek92',  ARRAY['jamie_k', 'kasia_gol', 'mike_fc'],              ARRAY[1, 2], 25)
) AS g(name, owner, members, leagues, created_days_ago);

INSERT INTO groups (id, name, invite_code, created_at, created_by)
SELECT g.id, g.name, upper(substr(md5('fiply-demo-code:' || g.name), 1, 8)),
       now() - make_interval(days => g.created_days_ago), g.owner_id
FROM demo_groups g
ON CONFLICT (id) DO NOTHING;

INSERT INTO group_members (group_id, user_id, role, joined_at)
SELECT g.id, g.owner_id, 'OWNER', now() - make_interval(days => g.created_days_ago)
FROM demo_groups g
UNION ALL
SELECT g.id, md5('fiply-demo:' || m.login)::uuid, 'MEMBER',
       now() - make_interval(days => g.created_days_ago) + make_interval(hours => m.n::int * 7)
FROM demo_groups g, unnest(g.members) WITH ORDINALITY AS m(login, n)
ON CONFLICT (group_id, user_id) DO NOTHING;

INSERT INTO group_leagues (group_id, league_api_id, season_year)
SELECT g.id, l.league_api_id, l.season_year
FROM demo_groups g
JOIN demo_leagues l ON l.pick = ANY (g.leagues)
ON CONFLICT DO NOTHING;

INSERT INTO group_season_members (group_id, league_api_id, season_year, user_id)
SELECT gm.group_id, gl.league_api_id, gl.season_year, gm.user_id
FROM group_members gm
JOIN group_leagues gl ON gl.group_id = gm.group_id AND gl.finished_at IS NULL
WHERE gm.group_id IN (SELECT id FROM demo_groups)
ON CONFLICT DO NOTHING;

INSERT INTO friendships (id, inviter_id, invitee_id, created_at, accepted_at)
SELECT md5('fiply-demo-friends:' || f.inviter || ':' || f.invitee)::uuid,
       md5('fiply-demo:' || f.inviter)::uuid, md5('fiply-demo:' || f.invitee)::uuid,
       now() - make_interval(days => f.days_ago),
       CASE WHEN f.accepted THEN now() - make_interval(days => f.days_ago) + interval '3 hours' END
FROM (VALUES
    ('jamie_k',    'kasia_gol', 38, true),
    ('bartek92',   'jamie_k',   30, true),
    ('jamie_k',    'mike_fc',   21, true),
    ('ola.typuje', 'jamie_k',   12, true),
    ('kasia_gol',  'bartek92',  70, true),
    ('tom.r',      'jamie_k',    1, false)
) AS f(inviter, invitee, days_ago, accepted)
WHERE NOT EXISTS (SELECT 1 FROM friendships x
                  WHERE (x.inviter_id = md5('fiply-demo:' || f.inviter)::uuid
                         AND x.invitee_id = md5('fiply-demo:' || f.invitee)::uuid)
                     OR (x.inviter_id = md5('fiply-demo:' || f.invitee)::uuid
                         AND x.invitee_id = md5('fiply-demo:' || f.inviter)::uuid));

CREATE TEMP TABLE demo_finished ON COMMIT DROP AS
SELECT ranked.*
FROM (SELECT f.api_id, f.kickoff_at, l.league_api_id, l.season_year, f.fulltime_home, f.fulltime_away, f.id AS fixture_id,
             row_number() OVER (PARTITION BY l.league_api_id ORDER BY f.kickoff_at DESC) AS n
      FROM fixtures f
      JOIN demo_leagues l ON l.season_id = f.season_id
      WHERE f.status = 'FINISHED' AND f.fulltime_home IS NOT NULL AND f.fulltime_away IS NOT NULL
        AND f.kickoff_at > now() - interval '30 days') ranked
WHERE ranked.n <= 9;

CREATE TEMP TABLE demo_upcoming ON COMMIT DROP AS
SELECT ranked.*
FROM (SELECT f.api_id, f.kickoff_at, l.league_api_id, l.season_year,
             row_number() OVER (PARTITION BY l.league_api_id ORDER BY f.kickoff_at) AS n
      FROM fixtures f
      JOIN demo_leagues l ON l.season_id = f.season_id
      WHERE f.status = 'UPCOMING' AND f.kickoff_at > now() + interval '3 hours') ranked
WHERE ranked.n <= 5;

CREATE TEMP TABLE demo_bettors ON COMMIT DROP AS
SELECT id, login, skill FROM demo_players WHERE login <> 'tom.r';

INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, fixture_season_year,
                              kickoff_at, bet_type, predicted_home_goals, predicted_away_goals,
                              created_at, updated_at)
SELECT md5('fiply-demo-bet:' || p.login || ':' || f.api_id || ':EXACT_SCORE')::uuid, p.id, 'MATCH',
       f.api_id, f.league_api_id, f.season_year, f.kickoff_at, 'EXACT_SCORE',
       CASE WHEN abs(hashtext(p.login || f.api_id)) % 10 < p.skill THEN f.fulltime_home
            ELSE abs(hashtext(p.login || f.api_id || 'h')) % 4 END,
       CASE WHEN abs(hashtext(p.login || f.api_id)) % 10 < p.skill THEN f.fulltime_away
            ELSE abs(hashtext(p.login || f.api_id || 'a')) % 3 END,
       f.kickoff_at - make_interval(hours => 5 + abs(hashtext(p.login || f.api_id || 't')) % 40),
       f.kickoff_at - make_interval(hours => 5 + abs(hashtext(p.login || f.api_id || 't')) % 40)
FROM demo_bettors p CROSS JOIN demo_finished f
ON CONFLICT DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, fixture_season_year,
                              kickoff_at, bet_type, predicted_cards_bucket, created_at, updated_at)
SELECT md5('fiply-demo-bet:' || p.login || ':' || f.api_id || ':CARDS')::uuid, p.id, 'MATCH',
       f.api_id, f.league_api_id, f.season_year, f.kickoff_at, 'CARDS',
       (ARRAY['ONE_TO_FOUR', 'ONE_TO_FOUR', 'FIVE_OR_MORE', 'ONE_TO_FOUR', 'NONE'])
           [1 + abs(hashtext(p.login || f.api_id || 'c')) % 5],
       f.kickoff_at - interval '5 hours', f.kickoff_at - interval '5 hours'
FROM demo_bettors p CROSS JOIN demo_finished f
WHERE abs(hashtext(p.login || f.api_id || 'cards?')) % 3 <> 0
ON CONFLICT DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, fixture_season_year,
                              kickoff_at, bet_type, predicted_player_api_id, created_at, updated_at)
SELECT md5('fiply-demo-bet:' || p.login || ':' || f.api_id || ':SCORER')::uuid, p.id, 'MATCH',
       f.api_id, f.league_api_id, f.season_year, f.kickoff_at, 'SCORER',
       (SELECT lp.player_api_id
        FROM fixture_lineups lu
        JOIN fixture_lineup_players lp ON lp.lineup_id = lu.id
        WHERE lu.fixture_id = f.fixture_id AND lp.starter AND lp.position = 'F' AND lp.player_api_id IS NOT NULL
        ORDER BY abs(hashtext(p.login || lp.player_api_id))
        LIMIT 1),
       f.kickoff_at - interval '5 hours', f.kickoff_at - interval '5 hours'
FROM demo_bettors p CROSS JOIN demo_finished f
WHERE abs(hashtext(p.login || f.api_id || 'scorer?')) % 2 = 0
  AND EXISTS (SELECT 1
              FROM fixture_lineups lu
              JOIN fixture_lineup_players lp ON lp.lineup_id = lu.id
              WHERE lu.fixture_id = f.fixture_id AND lp.starter AND lp.position = 'F'
                AND lp.player_api_id IS NOT NULL)
ON CONFLICT DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, fixture_season_year,
                              kickoff_at, bet_type, predicted_home_goals, predicted_away_goals,
                              created_at, updated_at)
SELECT md5('fiply-demo-bet:' || p.login || ':' || f.api_id || ':EXACT_SCORE')::uuid, p.id, 'MATCH',
       f.api_id, f.league_api_id, f.season_year, f.kickoff_at, 'EXACT_SCORE',
       abs(hashtext(p.login || f.api_id || 'h')) % 4, abs(hashtext(p.login || f.api_id || 'a')) % 3,
       now() - interval '1 hour', now() - interval '1 hour'
FROM demo_bettors p CROSS JOIN demo_upcoming f
WHERE p.login <> 'jamie_k' OR f.n <= 3
ON CONFLICT DO NOTHING;

INSERT INTO user_predictions (id, user_id, scope, league_api_id, season_year, market_type, predicted_team_api_id,
                              created_at, updated_at)
SELECT md5('fiply-demo-bet:' || p.login || ':' || l.league_api_id || ':COMPETITION_WINNER')::uuid, p.id, 'SEASON',
       l.league_api_id, l.season_year, 'COMPETITION_WINNER',
       (SELECT t.api_id
        FROM fixtures f
        JOIN teams t ON t.id IN (f.home_team_id, f.away_team_id)
        WHERE f.season_id = l.season_id
        GROUP BY t.api_id
        ORDER BY abs(hashtext(p.login || t.api_id)) % 4, count(*) FILTER (WHERE f.status = 'FINISHED'
                 AND ((t.id = f.home_team_id AND f.fulltime_home > f.fulltime_away)
                   OR (t.id = f.away_team_id AND f.fulltime_away > f.fulltime_home))) DESC, t.api_id
        LIMIT 1),
       now() - interval '20 days', now() - interval '20 days'
FROM demo_bettors p CROSS JOIN demo_leagues l
ON CONFLICT DO NOTHING;

SELECT u.login AS "gracz", u.email, count(p.id) AS "typy",
       count(p.id) FILTER (WHERE p.result = 'PENDING' AND p.kickoff_at < now()) AS "do rozliczenia"
FROM users u
LEFT JOIN user_predictions p ON p.user_id = u.id
WHERE u.demo
GROUP BY u.login, u.email
ORDER BY u.login;

SELECT string_agg(DISTINCT f.api_id::text, ' ') AS "mecze do rozliczenia"
FROM demo_finished f;

COMMIT;
