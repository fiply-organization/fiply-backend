package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.fixture.FixtureStatisticsDto;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.FixtureStatistic;
import com.fiply.football.internal.domain.FixtureStatisticRepository;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
class FixtureStatisticsSyncWriter {

    private static final String POSSESSION = "Ball Possession";
    private static final String EXPECTED_GOALS = "expected_goals";
    private static final String SHOTS_TOTAL = "Total Shots";
    private static final String SHOTS_ON_GOAL = "Shots on Goal";
    private static final String SHOTS_OFF_GOAL = "Shots off Goal";
    private static final String SHOTS_BLOCKED = "Blocked Shots";
    private static final String SAVES = "Goalkeeper Saves";
    private static final String CORNERS = "Corner Kicks";
    private static final String FOULS = "Fouls";
    private static final String OFFSIDES = "Offsides";
    private static final String YELLOW_CARDS = "Yellow Cards";
    private static final String RED_CARDS = "Red Cards";
    private static final String PASSES_TOTAL = "Total passes";
    private static final String PASSES_ACCURATE = "Passes accurate";

    private final FixtureStatisticRepository statisticRepository;
    private final FixtureRepository fixtureRepository;
    private final TeamRepository teamRepository;

    @Transactional
    public void upsertStatistics(long fixtureApiId, List<FixtureStatisticsDto> dtos) {
        Optional<Fixture> fixture = fixtureRepository.findDetailedByApiId(fixtureApiId);
        if (fixture.isEmpty()) {
            log.warn("Statistics skipped, fixture apiId={} is not synced yet", fixtureApiId);
            return;
        }
        for (FixtureStatisticsDto dto : dtos) {
            upsertTeamStatistics(fixture.get(), dto);
        }
    }

    private void upsertTeamStatistics(Fixture fixture, FixtureStatisticsDto dto) {
        if (dto.team() == null || dto.team().id() == null) {
            return;
        }
        Optional<Team> team = teamRepository.findByApiId(dto.team().id());
        if (team.isEmpty()) {
            log.warn("Statistics row skipped, team apiId={} is not synced yet", dto.team().id());
            return;
        }
        FixtureStatistic row = statisticRepository.findByFixtureAndTeam(fixture, team.get())
                .orElseGet(() -> statisticRepository.save(FixtureStatistic.fromApi(fixture, team.get())));
        List<FixtureStatisticsDto.Statistic> statistics = dto.statistics();
        boolean fullyTracked = StatisticValues.lists(statistics, PASSES_TOTAL);
        boolean shotsTracked = fullyTracked || StatisticValues.lists(statistics, SHOTS_TOTAL);
        row.updateFromApi(
                StatisticValues.intOf(statistics, POSSESSION),
                StatisticValues.decimalOf(statistics, EXPECTED_GOALS),
                StatisticValues.countOf(statistics, SHOTS_TOTAL, shotsTracked),
                StatisticValues.countOf(statistics, SHOTS_ON_GOAL, shotsTracked),
                StatisticValues.countOf(statistics, SHOTS_OFF_GOAL, shotsTracked),
                StatisticValues.countOf(statistics, SHOTS_BLOCKED, shotsTracked),
                StatisticValues.countOf(statistics, SAVES, fullyTracked),
                StatisticValues.countOf(statistics, CORNERS, shotsTracked),
                StatisticValues.countOf(statistics, FOULS, fullyTracked),
                StatisticValues.countOf(statistics, OFFSIDES, shotsTracked),
                StatisticValues.countOf(statistics, YELLOW_CARDS, shotsTracked),
                StatisticValues.countOf(statistics, RED_CARDS, shotsTracked),
                StatisticValues.countOf(statistics, PASSES_TOTAL, fullyTracked),
                StatisticValues.countOf(statistics, PASSES_ACCURATE, fullyTracked));
    }
}
