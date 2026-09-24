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
        @Schema(description = "Away goals, null before kickoff") Integer goalsAway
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
                fixture.goalsAway()
        );
    }
}
