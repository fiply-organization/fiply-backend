package com.typer.predictions.internal.domain;

import com.typer.shared.game.CardsBucket;
import com.typer.shared.game.SeasonMarketType;

public final class PickCounts {

    private PickCounts() {
    }

    public record ExactScore(Integer homeGoals, Integer awayGoals, Long total) {
    }

    public record Player(Long playerApiId, Long total) {
    }

    public record Cards(CardsBucket bucket, Long total) {
    }

    public record SeasonCandidate(SeasonMarketType marketType, Long candidateApiId, Long total) {
    }
}
