ALTER TABLE season_market_unlock ADD COLUMN closes_at TIMESTAMPTZ;

UPDATE season_market_unlock SET closes_at = '2027-01-01 00:00:00+01' WHERE id = 1;
