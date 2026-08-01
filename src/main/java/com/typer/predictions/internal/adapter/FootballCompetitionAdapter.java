package com.typer.predictions.internal.adapter;

import com.typer.football.FootballApi;
import com.typer.football.SeasonInfo;
import com.typer.predictions.internal.port.CompetitionPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Component
@RequiredArgsConstructor
class FootballCompetitionAdapter implements CompetitionPort {

    private final FootballApi footballApi;

    @Override
    public Optional<SeasonView> currentSeason(long leagueApiId) {
        return footballApi.currentSeason(leagueApiId).map(FootballCompetitionAdapter::toView);
    }

    @Override
    public Set<Long> seasonTeamApiIds(long leagueApiId) {
        return footballApi.seasonTeamApiIds(leagueApiId);
    }

    @Override
    public Set<Long> seasonPlayerApiIds(long leagueApiId) {
        return footballApi.seasonPlayerApiIds(leagueApiId);
    }

    @Override
    public Map<Long, String> teamNames(Collection<Long> teamApiIds) {
        return footballApi.teamNames(teamApiIds);
    }

    @Override
    public Map<Long, String> playerNames(Collection<Long> playerApiIds) {
        return footballApi.playerNames(playerApiIds);
    }

    private static SeasonView toView(SeasonInfo season) {
        return new SeasonView(season.year(), season.label(), season.firstKickoff(), season.hasStandings());
    }
}
