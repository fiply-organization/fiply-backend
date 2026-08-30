package com.typer.groups.internal.domain;

public record RulesetValues(
        int exactScore,
        int winner,
        int scorer,
        int assist,
        int cards,
        int seasonMarket
) {
}
