package com.typer.football.internal.client.dto.prediction;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.typer.football.internal.client.dto.common.LeagueRef;
import com.typer.football.internal.client.dto.fixture.FixtureDto;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PredictionDto(
        Predictions predictions,
        LeagueRef league,
        Teams teams,
        Comparison comparison,
        List<FixtureDto> h2h
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Predictions(
            Winner winner,
            @JsonProperty("win_or_draw") Boolean winOrDraw,
            @JsonProperty("under_over") String underOver,
            Goals goals,
            String advice,
            Percent percent
    ) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Winner(Long id, String name, String comment) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Goals(String home, String away) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Percent(String home, String draw, String away) {
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Teams(Team home, Team away) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Team(
                Long id,
                String name,
                String logo,
                @JsonProperty("last_5") Last5 last5,
                LeagueForm league
        ) {

            @JsonIgnoreProperties(ignoreUnknown = true)
            public record Last5(String form, String att, String def, GoalFlow goals) {

                @JsonIgnoreProperties(ignoreUnknown = true)
                public record GoalFlow(@JsonProperty("for") Amount forGoals, Amount against) {

                    @JsonIgnoreProperties(ignoreUnknown = true)
                    public record Amount(Integer total, Double average) {
                    }
                }
            }

            @JsonIgnoreProperties(ignoreUnknown = true)
            public record LeagueForm(
                    String form,
                    Fixtures fixtures,
                    Goals goals,
                    Biggest biggest,
                    @JsonProperty("clean_sheet") HomeAwayTotal cleanSheet,
                    @JsonProperty("failed_to_score") HomeAwayTotal failedToScore
            ) {

                @JsonIgnoreProperties(ignoreUnknown = true)
                public record HomeAwayTotal(Integer home, Integer away, Integer total) {
                }

                @JsonIgnoreProperties(ignoreUnknown = true)
                public record HomeAwayTotalText(String home, String away, String total) {
                }

                @JsonIgnoreProperties(ignoreUnknown = true)
                public record Fixtures(HomeAwayTotal played, HomeAwayTotal wins,
                                       HomeAwayTotal draws, HomeAwayTotal loses) {
                }

                @JsonIgnoreProperties(ignoreUnknown = true)
                public record Goals(@JsonProperty("for") GoalFlow forGoals, GoalFlow against) {

                    @JsonIgnoreProperties(ignoreUnknown = true)
                    public record GoalFlow(HomeAwayTotal total, HomeAwayTotalText average) {
                    }
                }

                @JsonIgnoreProperties(ignoreUnknown = true)
                public record Biggest(Streak streak, Score wins, Score loses) {

                    @JsonIgnoreProperties(ignoreUnknown = true)
                    public record Streak(Integer wins, Integer draws, Integer loses) {
                    }

                    @JsonIgnoreProperties(ignoreUnknown = true)
                    public record Score(String home, String away) {
                    }
                }
            }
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
