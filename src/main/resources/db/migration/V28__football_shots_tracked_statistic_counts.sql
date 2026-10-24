UPDATE fixture_statistics
SET shots_on_goal  = COALESCE(shots_on_goal, 0),
    shots_off_goal = COALESCE(shots_off_goal, 0),
    shots_blocked  = COALESCE(shots_blocked, 0),
    corner_kicks   = COALESCE(corner_kicks, 0),
    offsides       = COALESCE(offsides, 0),
    yellow_cards   = COALESCE(yellow_cards, 0),
    red_cards      = COALESCE(red_cards, 0)
WHERE passes_total IS NULL
  AND shots_total IS NOT NULL
  AND num_nulls(shots_on_goal, shots_off_goal, shots_blocked, corner_kicks, offsides, yellow_cards, red_cards) > 0;
