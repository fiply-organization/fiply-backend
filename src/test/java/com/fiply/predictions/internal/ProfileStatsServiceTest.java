package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.GroupedTally;
import com.fiply.predictions.internal.domain.PredictionTally;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.CompetitionPort;
import com.fiply.predictions.internal.port.CompetitionPort.CompetitionRef;
import com.fiply.predictions.internal.port.CurrentUserPort;
import com.fiply.predictions.internal.port.UserDirectoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileStatsServiceTest {

    private static final UUID PLAYER = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final long LA_LIGA = 140;
    private static final long PREMIER_LEAGUE = 39;

    @Mock
    UserPredictionRepository repository;
    @Mock
    CompetitionPort competitionPort;
    @Mock
    CurrentUserPort currentUserPort;
    @Mock
    UserDirectoryPort userDirectoryPort;

    ProfileStatsService service;

    @BeforeEach
    void setUp() {
        service = new ProfileStatsService(repository, competitionPort, currentUserPort, userDirectoryPort);
        when(currentUserPort.currentUserId()).thenReturn(PLAYER);
    }

    private void catalogHasBothLeagues() {
        when(competitionPort.competitions()).thenReturn(List.of(
                new CompetitionRef(LA_LIGA, "La Liga", "laliga.png"),
                new CompetitionRef(PREMIER_LEAGUE, "Premier League", "pl.png")));
    }

    @Test
    void stats_divideThePointsByTheMostTheSettledBetsCouldBring() {
        when(repository.tallyByUser(PLAYER)).thenReturn(new PredictionTally(100L, 61L, 2340L, 4000L));

        ProfileStats stats = service.stats();

        assertThat(stats.predictions()).as("settled bets only, the same base as the accuracy").isEqualTo(100);
        assertThat(stats.accuracy()).isEqualTo(0.585);
        assertThat(stats.wonPredictions()).isEqualTo(61);
        assertThat(stats.points()).isEqualTo(2340);
    }

    @Test
    void stats_withNothingSettled_leavesAccuracyNull() {
        when(repository.tallyByUser(PLAYER)).thenReturn(new PredictionTally(0L, 0L, 0L, 0L));

        ProfileStats stats = service.stats();

        assertThat(stats.accuracy())
                .as("a missing number is null so the front hides the row, never a fake zero")
                .isNull();
    }

    @Test
    void stats_cancelledMatchesAreOutsideTheDenominator() {
        when(repository.tallyByUser(PLAYER)).thenReturn(new PredictionTally(4L, 3L, 6L, 12L));

        assertThat(service.stats().accuracy())
                .as("six VOID bets neither help nor hurt")
                .isEqualTo(0.5);
    }

    @Test
    void competitionAccuracy_addsSeasonMarketsToTheMatchBetsOfTheSameCompetition() {
        when(repository.tallyByFixtureCompetition(PLAYER)).thenReturn(List.of(new GroupedTally(LA_LIGA, 4L, 4L, 3L, 6L, 10L)));
        when(repository.tallyByLeague(PLAYER)).thenReturn(List.of(new GroupedTally(LA_LIGA, 6L, 6L, 2L, 3L, 5L)));
        catalogHasBothLeagues();

        List<CompetitionAccuracy> rows = service.competitionAccuracy();

        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().competitionApiId()).isEqualTo(LA_LIGA);
        assertThat(rows.getFirst().predictions()).isEqualTo(10);
        assertThat(rows.getFirst().wonPredictions()).isEqualTo(5);
        assertThat(rows.getFirst().accuracy()).isEqualTo(0.6, within(1e-9));
    }

    @Test
    void competitionAccuracy_ordersTheBestCompetitionFirst() {
        when(repository.tallyByFixtureCompetition(PLAYER)).thenReturn(List.of(
                new GroupedTally(LA_LIGA, 4L, 4L, 1L, 2L, 10L),
                new GroupedTally(PREMIER_LEAGUE, 4L, 4L, 2L, 4L, 10L)));
        when(repository.tallyByLeague(PLAYER)).thenReturn(List.of());
        catalogHasBothLeagues();

        List<CompetitionAccuracy> rows = service.competitionAccuracy();

        assertThat(rows).extracting(CompetitionAccuracy::name)
                .containsExactly("Premier League", "La Liga");
    }

    @Test
    void competitionAccuracy_skipsCompetitionsWithNothingSettledYet() {
        when(repository.tallyByFixtureCompetition(PLAYER)).thenReturn(List.of(new GroupedTally(LA_LIGA, 4L, 0L, 0L, 0L, 0L)));
        when(repository.tallyByLeague(PLAYER)).thenReturn(List.of());
        catalogHasBothLeagues();

        assertThat(service.competitionAccuracy())
                .as("a bar with no settled bet behind it would be a made-up zero")
                .isEmpty();
    }

    @Test
    void competitionAccuracy_ignoresCompetitionsTheCatalogNoLongerKnows() {
        when(repository.tallyByFixtureCompetition(PLAYER)).thenReturn(List.of(new GroupedTally(9999L, 4L, 4L, 2L, 4L, 10L)));
        when(repository.tallyByLeague(PLAYER)).thenReturn(List.of());
        when(competitionPort.competitions()).thenReturn(List.of());

        assertThat(service.competitionAccuracy()).isEmpty();
    }

    @Test
    void competitionAccuracy_addsUpThePointsOfMatchBetsAndSeasonMarkets() {
        when(repository.tallyByFixtureCompetition(PLAYER)).thenReturn(List.of(new GroupedTally(LA_LIGA, 4L, 4L, 3L, 9L, 12L)));
        when(repository.tallyByLeague(PLAYER)).thenReturn(List.of(new GroupedTally(LA_LIGA, 1L, 1L, 1L, 30L, 30L)));
        catalogHasBothLeagues();

        assertThat(service.competitionAccuracy().getFirst().points())
                .as("the rows of the points card add up to the points on the profile")
                .isEqualTo(39);
    }

    @Test
    void statsOf_anyActivePlayerIsReadableSoTheGlobalRankingCanOpenTheirProfile() {
        UUID mate = UUID.randomUUID();
        when(userDirectoryPort.isActive(mate)).thenReturn(true);
        when(repository.tallyByUser(mate)).thenReturn(new PredictionTally(10L, 6L, 20L, 40L));

        assertThat(service.statsOf(mate).points()).isEqualTo(20);
    }

    @Test
    void statsOf_aDeletedOrUnknownAccountIsNotFound() {
        UUID stranger = UUID.randomUUID();
        when(userDirectoryPort.isActive(stranger)).thenReturn(false);

        assertThatThrownBy(() -> service.competitionAccuracyOf(stranger))
                .isInstanceOf(UserNotVisibleException.class);
    }

    @Test
    void competitionAccuracy_withoutAnyBets_isEmpty() {
        when(repository.tallyByFixtureCompetition(PLAYER)).thenReturn(List.of());
        when(repository.tallyByLeague(PLAYER)).thenReturn(List.of());
        when(competitionPort.competitions()).thenReturn(List.of());

        assertThat(service.competitionAccuracy()).isEmpty();
    }
}
