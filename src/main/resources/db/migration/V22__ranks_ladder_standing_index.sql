CREATE INDEX idx_player_rank_seasons_standing
    ON player_rank_seasons (
        sport,
        season_key,
        (-tier_index),
        (-(CASE WHEN tier_index >= 0 THEN floor(bar) ELSE settled_count END)),
        (-coalesce(accuracy, CAST('-Infinity' AS DOUBLE PRECISION))),
        user_id
    )
    INCLUDE (tier, tier_index, bar, settled_count, accuracy);

DROP INDEX idx_player_rank_seasons_ladder;
