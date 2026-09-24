package com.typer.football.internal.web;

import com.typer.football.FixtureInfo;
import com.typer.football.FixtureStatus;
import com.typer.football.TeamInfo;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "Match detail for the prediction screen.")
record FixtureDetailView(
        @Schema(description = "Fixture apiId") long apiId,
        @Schema(description = "Competition apiId") long leagueApiId,
        OffsetDateTime kickoffAt,
        @Schema(description = "Predictions lock at this time (equal to kickoff)") OffsetDateTime lockTime,
        @Schema(description = "Normalized status: UPCOMING/LIVE/FINISHED/POSTPONED/ABANDONED/CANCELLED") FixtureStatus status,
        @Schema(description = "Live minute when in play, otherwise null") Integer elapsed,
        TeamInfo home,
        TeamInfo away,
        @Schema(description = "Home goals, null before kickoff") Integer goalsHome,
        @Schema(description = "Away goals, null before kickoff") Integer goalsAway,
        @Schema(description = "Shoot-out goals of the home side, null unless the match went to penalties. "
                + "goalsHome and goalsAway stay the score at the end of play") Integer penaltyHome,
        @Schema(description = "Shoot-out goals of the away side, null unless the match went to penalties")
        Integer penaltyAway,
        @Schema(description = "True once the match has gone into extra time, so the timeline can draw its "
                + "separator even when nothing happened after the 90th minute") boolean extraTime
) {

    static FixtureDetailView from(FixtureInfo fixture) {
        return new FixtureDetailView(
                fixture.apiId(),
                fixture.leagueApiId(),
                fixture.kickoffAt(),
                fixture.kickoffAt(),
                fixture.status(),
                fixture.elapsed(),
                fixture.home(),
                fixture.away(),
                fixture.goalsHome(),
                fixture.goalsAway(),
                fixture.penaltyHome(),
                fixture.penaltyAway(),
                fixture.extraTime()
        );
    }
}
