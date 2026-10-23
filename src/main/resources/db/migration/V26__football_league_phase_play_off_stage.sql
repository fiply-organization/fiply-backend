UPDATE season_team_results team_result
SET stage = 'PLAY_OFF'
WHERE team_result.stage = 'ROUND_OF_32'
  AND EXISTS (SELECT 1
              FROM fixtures season_fixture
              WHERE season_fixture.season_id = team_result.season_id
                AND (lower(season_fixture.round) LIKE '%league stage%' OR lower(season_fixture.round) LIKE '%league phase%'));
