package com.fiply.predictions.internal.domain;

public record PredictionTally(Long settled, Long won, Long points, Long possible) {

    public Double accuracy() {
        return possible == null || possible == 0 ? null : (double) points / possible;
    }
}
