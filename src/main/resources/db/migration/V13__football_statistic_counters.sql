UPDATE fixture_statistics
SET shots_total      = COALESCE(shots_total, 0),
    shots_on_goal    = COALESCE(shots_on_goal, 0),
    shots_off_goal   = COALESCE(shots_off_goal, 0),
    shots_blocked    = COALESCE(shots_blocked, 0),
    goalkeeper_saves = COALESCE(goalkeeper_saves, 0),
    corner_kicks     = COALESCE(corner_kicks, 0),
    fouls            = COALESCE(fouls, 0),
    offsides         = COALESCE(offsides, 0),
    yellow_cards     = COALESCE(yellow_cards, 0),
    red_cards        = COALESCE(red_cards, 0),
    passes_total     = COALESCE(passes_total, 0),
    passes_accurate  = COALESCE(passes_accurate, 0)
WHERE num_nonnulls(possession, expected_goals, shots_total, shots_on_goal, shots_off_goal, shots_blocked,
                   goalkeeper_saves, corner_kicks, fouls, offsides, yellow_cards, red_cards,
                   passes_total, passes_accurate) > 0;
