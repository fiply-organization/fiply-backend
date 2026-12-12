ALTER TABLE user_predictions DROP CONSTRAINT ck_user_predictions_bet_type;

ALTER TABLE user_predictions ADD CONSTRAINT ck_user_predictions_bet_type CHECK (
    bet_type IS NULL OR
    (bet_type = 'EXACT_SCORE' AND predicted_home_goals IS NOT NULL AND predicted_away_goals IS NOT NULL) OR
    bet_type IN ('SCORER', 'ASSIST') OR
    (bet_type = 'CARDS' AND predicted_cards_bucket IS NOT NULL)
);
