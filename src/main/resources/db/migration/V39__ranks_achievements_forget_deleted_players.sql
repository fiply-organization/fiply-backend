DELETE FROM rank_changes WHERE user_id IN (SELECT id FROM users WHERE status = 'DELETED');
DELETE FROM rank_days WHERE user_id IN (SELECT id FROM users WHERE status = 'DELETED');
DELETE FROM player_rank_seasons WHERE user_id IN (SELECT id FROM users WHERE status = 'DELETED');
DELETE FROM user_achievements WHERE user_id IN (SELECT id FROM users WHERE status = 'DELETED');
