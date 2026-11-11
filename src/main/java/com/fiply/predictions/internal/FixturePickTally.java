package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.PickCounts;

import java.util.List;

public record FixturePickTally(List<PickCounts.ExactScore> scores,
                               List<PickCounts.Player> scorers,
                               List<PickCounts.Player> assists,
                               List<PickCounts.Cards> cards) {
}
