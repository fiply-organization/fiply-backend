package com.fiply.football.internal.client.dto.prediction;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PredictionDto(Predictions predictions, Comparison comparison) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Predictions(Winner winner, String advice, Percent percent) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Winner(Long id) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Percent(String home, String draw, String away) {
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Comparison(
            Pair form,
            Pair att,
            Pair def,
            @JsonProperty("poisson_distribution") Pair poissonDistribution,
            Pair h2h,
            Pair goals,
            Pair total
    ) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Pair(String home, String away) {
        }
    }
}
