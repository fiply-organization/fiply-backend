CREATE INDEX idx_rank_days_latest
    ON rank_days (sport, season_key, user_id, day DESC)
    INCLUDE (tier_index, bar, settled_count, accuracy);
ANALYZE rank_days;
