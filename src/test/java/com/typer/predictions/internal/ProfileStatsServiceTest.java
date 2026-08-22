package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.GroupedTally;
import com.typer.predictions.internal.domain.PredictionTally;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CompetitionPort;
import com.typer.predictions.internal.port.CompetitionPort.CompetitionRef;
import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.predictions.internal.port.FixturePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileStatsServiceTest {

    private static final UUID PLAYER = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final long LA_LIGA = 140;
    private static final long PREMIER_LEAGUE = 39;

    @Mock
    UserPredictionRepository repository;
    @Mock
    FixturePort fixturePort;
    @Mock
    CompetitionPort competitionPort;
    @Mock
    CurrentUserPort currentUserPort;

    ProfileStatsService service;

    @BeforeEach
    void setUp() {
        service = new ProfileStatsService(repository, fixturePort, competitionPort, currentUserPort);
        when(currentUserPort.currentUserId()).thenReturn(PLAYER);
    }

    private void catalogHasBothLeagues() {
        when(competitionPort.competitions()).thenReturn(List.of(
                new CompetitionRef(LA_LIGA, "La Liga", "laliga.png"),
                new CompetitionRef(PREMIER_LEAGUE, "Premier League", "pl.png")));
    }

    @Test
    void stats_countHitsAgainstSettledBetsOnly() {
        when(repository.tallyByUser(PLAYER)).thenReturn(new PredictionTally(156L, 100L, 57L, 2340L));

        ProfileStats stats = service.stats();

        assertThat(stats.predictions()).as("every bet placed, settled or not").isEqualTo(156);
        assertThat(stats.accuracy()).isEqualTo(0.57);
        assertThat(stats.points()).isEqualTo(2340);
    }

    @Test
    void stats_withNothingSettled_leavesAccuracyNull() {
        when(repository.tallyByUser(PLAYER)).thenReturn(new PredictionTally(4L, 0L, 0L, 0L));

        ProfileStats stats = service.stats();

        assertThat(stats.accuracy())
                .as("a missing number is null so the front hides the row, never a fake zero")
                .isNull();
    }

    @Test
    void stats_cancelledMatchesAreOutsideTheDenominator() {
        when(repository.tallyByUser(PLAYER)).thenReturn(new PredictionTally(10L, 4L, 2L, 6L));

        assertThat(service.stats().accuracy())
                .as("six VOID bets neither help nor hurt")
                .isEqualTo(0.5);
    }

    @Test
    void competitionAccuracy_addsSeasonMarketsToTheMatchBetsOfTheSameCompetition() {
        when(repository.tallyByFixture(PLAYER)).thenReturn(List.of(new GroupedTally(1001L, 4L, 4L, 3L)));
        when(fixturePort.leaguesOf(anyCollection())).thenReturn(Map.of(1001L, LA_LIGA));
        when(repository.tallyByLeague(PLAYER)).thenReturn(List.of(new GroupedTally(LA_LIGA, 6L, 6L, 3L)));
        catalogHasBothLeagues();

        List<CompetitionAccuracy> rows = service.competitionAccuracy();

        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().competitionApiId()).isEqualTo(LA_LIGA);
        assertThat(rows.getFirst().predictions()).isEqualTo(10);
        assertThat(rows.getFirst().accuracy()).isEqualTo(0.6, within(1e-9));
    }

    @Test
    void competitionAccuracy_ordersTheBestCompetitionFirst() {
        when(repository.tallyByFixture(PLAYER)).thenReturn(List.of(
                new GroupedTally(1001L, 4L, 4L, 2L),
                new GroupedTally(2002L, 4L, 4L, 4L)));
        when(fixturePort.leaguesOf(anyCollection()))
                .thenReturn(Map.of(1001L, LA_LIGA, 2002L, PREMIER_LEAGUE));
        when(repository.tallyByLeague(PLAYER)).thenReturn(List.of());
        catalogHasBothLeagues();

        List<CompetitionAccuracy> rows = service.competitionAccuracy();

        assertThat(rows).extracting(CompetitionAccuracy::name)
                .containsExactly("Premier League", "La Liga");
    }

    @Test
    void competitionAccuracy_skipsCompetitionsWithNothingSettledYet() {
        when(repository.tallyByFixture(PLAYER)).thenReturn(List.of(new GroupedTally(1001L, 4L, 0L, 0L)));
        when(fixturePort.leaguesOf(anyCollection())).thenReturn(Map.of(1001L, LA_LIGA));
        when(repository.tallyByLeague(PLAYER)).thenReturn(List.of());
        catalogHasBothLeagues();

        assertThat(service.competitionAccuracy())
                .as("a bar with no settled bet behind it would be a made-up zero")
                .isEmpty();
    }

    @Test
    void competitionAccuracy_ignoresMatchesTheCatalogNoLongerKnows() {
        when(repository.tallyByFixture(PLAYER)).thenReturn(List.of(new GroupedTally(9999L, 4L, 4L, 4L)));
        when(fixturePort.leaguesOf(anyCollection())).thenReturn(Map.of());
        when(repository.tallyByLeague(PLAYER)).thenReturn(List.of());
        when(competitionPort.competitions()).thenReturn(List.of());

        assertThat(service.competitionAccuracy()).isEmpty();
    }

    @Test
    void competitionAccuracy_withoutAnyBets_asksFootballNothing() {
        when(repository.tallyByFixture(PLAYER)).thenReturn(List.of());
        when(repository.tallyByLeague(PLAYER)).thenReturn(List.of());
        when(competitionPort.competitions()).thenReturn(List.of());

        assertThat(service.competitionAccuracy()).isEmpty();
        verifyNoInteractions(fixturePort);
    }
}
