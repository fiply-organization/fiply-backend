package com.typer.ranks.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.rank")
public record RankProperties(
        int windowSize,
        int minPredictions,
        int topRating,
        double curve
) {
}
