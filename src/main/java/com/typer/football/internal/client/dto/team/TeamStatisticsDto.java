package com.typer.football.internal.client.dto.team;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.typer.football.internal.client.dto.common.LeagueRef;
import com.typer.football.internal.client.dto.common.TeamRef;

import java.util.List;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TeamStatisticsDto(
        LeagueRef league,
        TeamRef team,
        String form,
        Fixtures fixtures,
        Goals goals,
        Biggest biggest,
        @JsonProperty("clean_sheet") HomeAwayTotal cleanSheet,
        @JsonProperty("failed_to_score") HomeAwayTotal failedToScore,
        Penalty penalty,
        List<Lineup> lineups,
        Cards cards
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record HomeAwayTotal(Integer home, Integer away, Integer total) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record HomeAwayTotalText(String home, String away, String total) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Count(Integer total, String percentage) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record OverUnder(Integer over, Integer under) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Fixtures(
            HomeAwayTotal played,
            HomeAwayTotal wins,
            HomeAwayTotal draws,
            HomeAwayTotal loses
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Goals(@JsonProperty("for") GoalFlow forGoals, GoalFlow against) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record GoalFlow(
                HomeAwayTotal total,
                HomeAwayTotalText average,
                Map<String, Count> minute,
                @JsonProperty("under_over") Map<String, OverUnder> underOver
        ) {
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Biggest(
            Streak streak,
            Score wins,
            Score loses,
            GoalsHomeAway goals
    ) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Streak(Integer wins, Integer draws, Integer loses) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Score(String home, String away) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record GoalsHomeAway(@JsonProperty("for") HomeAway forGoals, HomeAway against) {

            @JsonIgnoreProperties(ignoreUnknown = true)
            public record HomeAway(Integer home, Integer away) {
            }
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Penalty(Count scored, Count missed, Integer total) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Lineup(String formation, Integer played) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Cards(Map<String, Count> yellow, Map<String, Count> red) {
    }
}
