package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.common.TeamRef;
import com.fiply.football.internal.client.dto.fixture.FixtureStatisticsDto;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.FixtureStatistic;
import com.fiply.football.internal.domain.FixtureStatisticRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FixtureStatisticsSyncWriterTest {

    private static final long FIXTURE_API_ID = 9001L;

    @Mock
    FixtureStatisticRepository statisticRepository;

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    TeamRepository teamRepository;

    private FixtureStatisticsSyncWriter writer;
    private Fixture fixture;
    private Team home;

    @BeforeEach
    void setUp() {
        writer = new FixtureStatisticsSyncWriter(statisticRepository, fixtureRepository, teamRepository);
        League league = League.fromApi(1001L, "Mock League", "League", null, "Mockland", "MK", null);
        Season season = Season.fromApi(league, 2026, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"), true);
        home = Team.fromApi(2001L, "Mock United", "MUN", null, null);
        Team away = Team.fromApi(2002L, "Mock City", "MCI", null, null);
        fixture = Fixture.fromApi(FIXTURE_API_ID, season, home, away,
                OffsetDateTime.parse("2026-07-05T14:00:00+00:00"), "Regular Season - 5");
    }

    private static FixtureStatisticsDto dto(FixtureStatisticsDto.Statistic... statistics) {
        return new FixtureStatisticsDto(new TeamRef(2001L, "Mock United", null), Arrays.asList(statistics));
    }

    private static FixtureStatisticsDto.Statistic stat(String type, Object value) {
        return new FixtureStatisticsDto.Statistic(type, value);
    }

    private FixtureStatistic stubCreatedRow() {
        FixtureStatistic created = FixtureStatistic.fromApi(fixture, home);
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(home));
        when(statisticRepository.findByFixtureAndTeam(fixture, home)).thenReturn(Optional.empty());
        when(statisticRepository.save(any(FixtureStatistic.class))).thenReturn(created);
        return created;
    }

    @Test
    void upsertStatistics_parsesNumbersPercentagesAndDecimals() {
        FixtureStatistic created = stubCreatedRow();

        writer.upsertStatistics(FIXTURE_API_ID, List.of(dto(
                stat("Ball Possession", "62%"),
                stat("expected_goals", "1.87"),
                stat("Total Shots", 14),
                stat("Shots on Goal", 6),
                stat("Goalkeeper Saves", 3),
                stat("Yellow Cards", 2))));

        assertThat(created.getPossession()).isEqualTo(62);
        assertThat(created.getExpectedGoals()).isEqualByComparingTo(new BigDecimal("1.87"));
        assertThat(created.getShotsTotal()).isEqualTo(14);
        assertThat(created.getShotsOnGoal()).isEqualTo(6);
        assertThat(created.getGoalkeeperSaves()).isEqualTo(3);
        assertThat(created.getYellowCards()).isEqualTo(2);
    }

    @Test
    void upsertStatistics_missingAndNullValuesStayNullRatherThanZero() {
        FixtureStatistic created = stubCreatedRow();

        writer.upsertStatistics(FIXTURE_API_ID, List.of(dto(
                stat("Fouls", 5),
                stat("Ball Possession", null))));

        assertThat(created.getFouls()).isEqualTo(5);
        assertThat(created.getPossession()).isNull();
        assertThat(created.getExpectedGoals()).isNull();
        assertThat(created.getCornerKicks()).isNull();
    }

    @Test
    void upsertStatistics_aCounterTheProviderListsAsNullIsZero() {
        FixtureStatistic created = stubCreatedRow();

        writer.upsertStatistics(FIXTURE_API_ID, List.of(dto(
                stat("Yellow Cards", 1),
                stat("Red Cards", null),
                stat("Offsides", null),
                stat("Corner Kicks", null),
                stat("Ball Possession", null),
                stat("expected_goals", null))));

        assertThat(created.getYellowCards()).isEqualTo(1);
        assertThat(created.getRedCards()).as("the provider sends null for a count that has not happened").isZero();
        assertThat(created.getOffsides()).isZero();
        assertThat(created.getCornerKicks()).isZero();
        assertThat(created.getPossession()).as("a share is not a count, so null stays unknown").isNull();
        assertThat(created.getExpectedGoals()).isNull();
        assertThat(created.getFouls()).as("a counter the provider did not list at all stays unknown").isNull();
    }

    @Test
    void upsertStatistics_aCounterLeftOutOfAFullyTrackedMatchIsZero() {
        FixtureStatistic created = stubCreatedRow();

        writer.upsertStatistics(FIXTURE_API_ID, List.of(dto(
                stat("Total Shots", 2),
                stat("Ball Possession", "55%"),
                stat("Total passes", 48),
                stat("Passes accurate", 41))));

        assertThat(created.getGoalkeeperSaves())
                .as("the provider drops a count nobody has yet, as it does early in a match")
                .isZero();
        assertThat(created.getOffsides()).isZero();
        assertThat(created.getFouls()).isZero();
        assertThat(created.getExpectedGoals()).as("xG is not a count and stays unknown").isNull();
    }

    @Test
    void upsertStatistics_aMatchWithoutPassesIsOnlyPartlyCoveredSoItsGapsStayUnknown() {
        FixtureStatistic created = stubCreatedRow();

        writer.upsertStatistics(FIXTURE_API_ID, List.of(dto(
                stat("Shots on Goal", 9),
                stat("Total Shots", 12),
                stat("Corner Kicks", 3))));

        assertThat(created.getGoalkeeperSaves())
                .as("an early qualifier comes with shots but no saves, fouls or passes")
                .isNull();
        assertThat(created.getFouls()).isNull();
        assertThat(created.getPassesTotal()).isNull();
        assertThat(created.getPassesAccurate()).isNull();
    }

    @Test
    void upsertStatistics_aShotsOnlyMatchCountsAMissingOffsideOrCardAsZero() {
        FixtureStatistic created = stubCreatedRow();

        writer.upsertStatistics(FIXTURE_API_ID, List.of(dto(
                stat("Total Shots", 7),
                stat("Shots on Goal", 2),
                stat("Corner Kicks", 4),
                stat("Yellow Cards", null))));

        assertThat(created.getOffsides())
                .as("an early qualifier lists offsides once there is one, so none yet is 0 like the cards")
                .isZero();
        assertThat(created.getYellowCards()).isZero();
        assertThat(created.getRedCards()).isZero();
        assertThat(created.getShotsBlocked()).isZero();
        assertThat(created.getShotsOffGoal()).isZero();
        assertThat(created.getFouls()).isNull();
        assertThat(created.getGoalkeeperSaves()).isNull();
    }

    @Test
    void upsertStatistics_aBlockWithoutShotsOrPassesKeepsMissingCountersUnknown() {
        FixtureStatistic created = stubCreatedRow();

        writer.upsertStatistics(FIXTURE_API_ID, List.of(dto(stat("Yellow Cards", 1))));

        assertThat(created.getYellowCards()).isEqualTo(1);
        assertThat(created.getOffsides()).isNull();
        assertThat(created.getCornerKicks()).isNull();
        assertThat(created.getShotsTotal()).isNull();
    }

    @Test
    void upsertStatistics_unparsableValueIsDroppedInsteadOfFailing() {
        FixtureStatistic created = stubCreatedRow();

        writer.upsertStatistics(FIXTURE_API_ID, List.of(dto(
                stat("Total Shots", "n/a"),
                stat("expected_goals", ""))));

        assertThat(created.getShotsTotal()).isNull();
        assertThat(created.getExpectedGoals()).isNull();
    }

    @Test
    void upsertStatistics_skipsWhenFixtureIsNotSynced() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.empty());

        writer.upsertStatistics(FIXTURE_API_ID, List.of(dto(stat("Total Shots", 5))));

        verify(statisticRepository, never()).save(any());
    }

    @Test
    void upsertStatistics_skipsRowsForUnsyncedTeams() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.empty());

        writer.upsertStatistics(FIXTURE_API_ID, List.of(dto(stat("Total Shots", 5))));

        verify(statisticRepository, never()).save(any());
    }
}
