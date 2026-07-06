package com.typer.football;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface FootballApi {

    List<CompetitionInfo> competitions();

    List<CompetitionDayCount> fixtureCounts(LocalDate date);

    List<FixtureInfo> fixtures(long leagueApiId, LocalDate date);

    Optional<FixtureInfo> fixture(long fixtureApiId);

    List<PlayerCandidate> fixtureSquads(long fixtureApiId);

    Optional<FixtureResultSnapshot> resultSnapshot(long fixtureApiId);
}
