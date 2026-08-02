package com.typer.predictions.internal;

import com.typer.shared.game.SeasonMarketType;

import java.util.List;

public record SaveSeasonPicksCommand(List<Pick> picks) {

    public record Pick(SeasonMarketType type, Long teamApiId, Long playerApiId) {
    }
}
