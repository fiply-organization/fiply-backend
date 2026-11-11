package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.PendingSeason;
import com.fiply.predictions.internal.domain.PredictionResult;
import com.fiply.predictions.internal.domain.SeasonMarketResult;
import com.fiply.predictions.internal.domain.SeasonMarketResultRepository;
import com.fiply.predictions.internal.domain.SeasonMarketVoid;
import com.fiply.predictions.internal.domain.SeasonMarketVoidRepository;
import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.domain.UserPointsTotal;
import com.fiply.predictions.internal.port.CompetitionPort;
import com.fiply.predictions.internal.port.GroupContextPort;
import com.fiply.shared.events.UserPointsRecalculatedEvent;
import com.fiply.shared.game.PredictionOutcome;
import com.fiply.shared.game.SeasonMarketType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SeasonMarketResolverTest {

    private static final OffsetDateTime SETTLED_AT = OffsetDateTime.parse("2026-08-01T12:00:00Z");

    private static final long LEAGUE = 1001L;
    private static final int YEAR = 2026;
    private static final long CHAMPION = 2001L;
    private static final UUID WINNER_USER = UUID.randomUUID();
    private static final UUID LOSER_USER = UUID.randomUUID();
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-08-01T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW.toInstant(), ZoneOffset.UTC);
    private static final OffsetDateTime FIRST_RESOLVED_AT = NOW.minusDays(3);
    private static final LocalDate RECENTLY = NOW.toLocalDate().minusDays(2);
    private static final LocalDate LONG_AGO = NOW.toLocalDate().minusDays(31);

    @Mock
    UserPredictionRepository predictionRepository;

    @Mock
    SeasonMarketResultRepository resultRepository;

    @Mock
    SeasonMarketVoidRepository voidRepository;

    @Mock
    CompetitionPort competitionPort;

    @Mock
    GroupContextPort groupContextPort;

    @Mock
    ApplicationEventPublisher eventPublisher;

    private SeasonMarketResolver resolver() {
        return new SeasonMarketResolver(predictionRepository, resultRepository, voidRepository, competitionPort,
                groupContextPort, eventPublisher, TransactionOperations.withoutTransaction(), CLOCK);
    }

    private void seasonEndedWithChampion() {
        when(competitionPort.finishedSeasonOutcome(LEAGUE, YEAR)).thenReturn(Optional.of(
                new CompetitionPort.SeasonOutcomeView(Map.of(SeasonMarketType.COMPETITION_WINNER, Set.of(CHAMPION)), false, RECENTLY)));
    }

    private void aLeagueTitlePaysThirty() {
        when(groupContextPort.seasonMarketPoints(SeasonMarketType.COMPETITION_WINNER, false)).thenReturn(30);
    }

    private static UserPrediction pick(UUID userId, long teamApiId) {
        return UserPrediction.seasonTeamPick(userId, LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER, teamApiId);
    }

    @Test
    void aSeasonStillRunningSettlesNothing() {
        when(competitionPort.finishedSeasonOutcome(LEAGUE, YEAR)).thenReturn(Optional.empty());

        assertThat(resolver().resolveSeason(LEAGUE, YEAR)).isZero();

        verify(resultRepository, never()).save(any());
        verify(predictionRepository, never()).findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR);
    }

    @Test
    void aSeasonThatFailsToSettleDoesNotStopTheOthers() {
        long brokenLeague = 1002L;
        when(predictionRepository.findSeasonsAwaitingSettlement()).thenReturn(List.of(
                new PendingSeason(brokenLeague, YEAR), new PendingSeason(LEAGUE, YEAR)));
        when(competitionPort.finishedSeasonOutcome(brokenLeague, YEAR))
                .thenThrow(new IllegalStateException("broken season"));
        seasonEndedWithChampion();
        aLeagueTitlePaysThirty();
        UserPrediction hit = pick(WINNER_USER, CHAMPION);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR)).thenReturn(List.of(hit));
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketTypeOrderById(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER)).thenReturn(List.of());

        assertThat(resolver().resolveSettledSeasons()).isEqualTo(1);

        assertThat(hit.getResult()).isEqualTo(PredictionResult.WON);
    }

    @Test
    void hitsScoreTheRulesetPointsAndMissesScoreNothing() {
        seasonEndedWithChampion();
        aLeagueTitlePaysThirty();
        UserPrediction hit = pick(WINNER_USER, CHAMPION);
        UserPrediction miss = pick(LOSER_USER, 2002L);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR)).thenReturn(List.of(hit, miss));
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketTypeOrderById(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER)).thenReturn(List.of());

        assertThat(resolver().resolveSeason(LEAGUE, YEAR)).isEqualTo(2);

        assertThat(hit.getOutcome()).isEqualTo(PredictionOutcome.HIT);
        assertThat(hit.getResult()).isEqualTo(PredictionResult.WON);
        assertThat(hit.getGlobalPoints()).isEqualTo(30);
        assertThat(miss.getOutcome()).isEqualTo(PredictionOutcome.MISS);
        assertThat(miss.getResult()).isEqualTo(PredictionResult.LOST);
        assertThat(miss.getGlobalPoints()).isZero();
    }

    @Test
    void aCompetitionAFinalDecidesPaysTheFinalsPrice() {
        when(competitionPort.finishedSeasonOutcome(LEAGUE, YEAR)).thenReturn(Optional.of(
                new CompetitionPort.SeasonOutcomeView(Map.of(SeasonMarketType.COMPETITION_WINNER, Set.of(CHAMPION)), true, RECENTLY)));
        when(groupContextPort.seasonMarketPoints(SeasonMarketType.COMPETITION_WINNER, true)).thenReturn(20);
        UserPrediction hit = pick(WINNER_USER, CHAMPION);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR)).thenReturn(List.of(hit));
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketTypeOrderById(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER)).thenReturn(List.of());

        resolver().resolveSeason(LEAGUE, YEAR);

        assertThat(hit.getGlobalPoints()).isEqualTo(20);
    }

    @Test
    void everyAffectedPlayerGetsAnAbsoluteTotalPublished() {
        seasonEndedWithChampion();
        aLeagueTitlePaysThirty();
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR))
                .thenReturn(List.of(pick(WINNER_USER, CHAMPION)));
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketTypeOrderById(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER)).thenReturn(List.of());
        when(predictionRepository.sumGlobalPointsByUserIds(Set.of(WINNER_USER)))
                .thenReturn(List.of(new UserPointsTotal(WINNER_USER, 23L)));

        resolver().resolveSeason(LEAGUE, YEAR);

        ArgumentCaptor<UserPointsRecalculatedEvent> published =
                ArgumentCaptor.forClass(UserPointsRecalculatedEvent.class);
        verify(eventPublisher).publishEvent(published.capture());
        assertThat(published.getValue().userId()).isEqualTo(WINNER_USER);
        assertThat(published.getValue().totalPoints())
                .as("the event carries a total, never a delta, so replays cannot double count")
                .isEqualTo(23);
    }

    @Test
    void aCorrectedOutcomeReplacesTheStoredWinnerInsteadOfPilingUp() {
        seasonEndedWithChampion();
        aLeagueTitlePaysThirty();
        UserPrediction hit = pick(WINNER_USER, CHAMPION);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR)).thenReturn(List.of(hit));
        SeasonMarketResult stored = SeasonMarketResult.team(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER, 2002L, NOW.minusDays(1));
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketTypeOrderById(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER)).thenReturn(List.of(stored));

        resolver().resolveSeason(LEAGUE, YEAR);

        verify(resultRepository).deleteAll(List.of(stored));
        ArgumentCaptor<SeasonMarketResult> saved = ArgumentCaptor.forClass(SeasonMarketResult.class);
        verify(resultRepository).save(saved.capture());
        assertThat(saved.getValue().winnerApiId())
                .as("a corrected outcome replaces the old winner rather than piling up next to it")
                .isEqualTo(CHAMPION);
        assertThat(hit.getGlobalPoints()).isEqualTo(30);
    }

    @Test
    void aMarketWithoutDataIsSkippedWhileTheRestSettle() {
        when(competitionPort.finishedSeasonOutcome(LEAGUE, YEAR)).thenReturn(Optional.of(
                new CompetitionPort.SeasonOutcomeView(Map.of(SeasonMarketType.COMPETITION_WINNER, Set.of(CHAMPION)), false, RECENTLY)));
        aLeagueTitlePaysThirty();
        UserPrediction settled = pick(WINNER_USER, CHAMPION);
        UserPrediction noData = UserPrediction.seasonPlayerPick(
                LOSER_USER, LEAGUE, YEAR, SeasonMarketType.MOST_CLEAN_SHEETS_GK, 7001L);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR))
                .thenReturn(List.of(settled, noData));
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketTypeOrderById(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER)).thenReturn(List.of());

        assertThat(resolver().resolveSeason(LEAGUE, YEAR)).isEqualTo(1);

        assertThat(noData.getResult())
                .as("clean sheets need line-ups we may not have for an old season, so the market waits")
                .isEqualTo(PredictionResult.PENDING);
    }

    @Test
    void aSeasonThatStaysPartlySettledIsNotScoredAgainOnTheNextTick() {
        when(competitionPort.finishedSeasonOutcome(LEAGUE, YEAR)).thenReturn(Optional.of(
                new CompetitionPort.SeasonOutcomeView(Map.of(SeasonMarketType.COMPETITION_WINNER, Set.of(CHAMPION)), false, RECENTLY)));
        UserPrediction alreadySettled = pick(WINNER_USER, CHAMPION);
        alreadySettled.applyScoring(PredictionOutcome.HIT, PredictionResult.WON, 5, 5, SETTLED_AT);
        UserPrediction stillWaiting = UserPrediction.seasonPlayerPick(
                LOSER_USER, LEAGUE, YEAR, SeasonMarketType.MOST_CLEAN_SHEETS_GK, 7001L);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR))
                .thenReturn(List.of(alreadySettled, stillWaiting));
        SeasonMarketResult stored = SeasonMarketResult.team(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER, CHAMPION, FIRST_RESOLVED_AT);
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketTypeOrderById(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER)).thenReturn(List.of(stored));

        assertThat(resolver().resolveSeason(LEAGUE, YEAR))
                .as("the missing market keeps the season in the queue, but there is nothing left to settle")
                .isZero();

        assertThat(stored.getResolvedAt())
                .as("resolvedAt has to keep meaning when the market was first decided")
                .isEqualTo(FIRST_RESOLVED_AT);
        verify(eventPublisher, never()).publishEvent(any(UserPointsRecalculatedEvent.class));
    }

    @Test
    void aCorrectedWinnerStillRescoresTheAlreadySettledPicks() {
        when(competitionPort.finishedSeasonOutcome(LEAGUE, YEAR)).thenReturn(Optional.of(
                new CompetitionPort.SeasonOutcomeView(Map.of(SeasonMarketType.COMPETITION_WINNER, Set.of(CHAMPION)), false, RECENTLY)));
        aLeagueTitlePaysThirty();
        UserPrediction settledAgainstTheOldWinner = pick(WINNER_USER, CHAMPION);
        settledAgainstTheOldWinner.applyScoring(PredictionOutcome.MISS, PredictionResult.LOST, 0, 10, SETTLED_AT);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR))
                .thenReturn(List.of(settledAgainstTheOldWinner));
        SeasonMarketResult stored = SeasonMarketResult.team(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER, CHAMPION + 1, FIRST_RESOLVED_AT);
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketTypeOrderById(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER)).thenReturn(List.of(stored));

        assertThat(resolver().resolveSeason(LEAGUE, YEAR))
                .as("a market whose winner changed has to reach the picks that were scored against the old one")
                .isEqualTo(1);

        assertThat(settledAgainstTheOldWinner.getResult()).isEqualTo(PredictionResult.WON);
        ArgumentCaptor<SeasonMarketResult> saved = ArgumentCaptor.forClass(SeasonMarketResult.class);
        verify(resultRepository).save(saved.capture());
        assertThat(saved.getValue().getResolvedAt()).isEqualTo(NOW);
    }

    @Test
    void everySideRelegatedDirectlyHitsTheRelegationMarket() {
        long downOne = 2011L;
        long downTwo = 2012L;
        when(competitionPort.finishedSeasonOutcome(LEAGUE, YEAR)).thenReturn(Optional.of(
                new CompetitionPort.SeasonOutcomeView(
                        Map.of(SeasonMarketType.WORST_RELEGATED, Set.of(downOne, downTwo)), false, RECENTLY)));
        when(groupContextPort.seasonMarketPoints(SeasonMarketType.WORST_RELEGATED, false)).thenReturn(15);
        UserPrediction first = relegationPick(WINNER_USER, downOne);
        UserPrediction second = relegationPick(LOSER_USER, downTwo);
        UserPrediction survivor = relegationPick(UUID.randomUUID(), 2013L);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR))
                .thenReturn(List.of(first, second, survivor));
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketTypeOrderById(
                LEAGUE, YEAR, SeasonMarketType.WORST_RELEGATED)).thenReturn(List.of());

        resolver().resolveSeason(LEAGUE, YEAR);

        assertThat(first.getGlobalPoints()).isEqualTo(15);
        assertThat(second.getGlobalPoints())
                .as("both sides went down, so both picks came in, not only the bottom one")
                .isEqualTo(15);
        assertThat(survivor.getResult()).isEqualTo(PredictionResult.LOST);
        verify(resultRepository, times(2)).save(any(SeasonMarketResult.class));
    }

    @Test
    void theSameLeadersAgainChangeNothing() {
        when(competitionPort.finishedSeasonOutcome(LEAGUE, YEAR)).thenReturn(Optional.of(
                new CompetitionPort.SeasonOutcomeView(
                        Map.of(SeasonMarketType.TOP_SCORER, Set.of(7001L, 7002L)), false, RECENTLY)));
        UserPrediction settled = UserPrediction.seasonPlayerPick(
                WINNER_USER, LEAGUE, YEAR, SeasonMarketType.TOP_SCORER, 7002L);
        settled.applyScoring(PredictionOutcome.HIT, PredictionResult.WON, 20, 20, SETTLED_AT);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR)).thenReturn(List.of(settled));
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketTypeOrderById(
                LEAGUE, YEAR, SeasonMarketType.TOP_SCORER)).thenReturn(List.of(
                SeasonMarketResult.player(LEAGUE, YEAR, SeasonMarketType.TOP_SCORER, 7002L, FIRST_RESOLVED_AT),
                SeasonMarketResult.player(LEAGUE, YEAR, SeasonMarketType.TOP_SCORER, 7001L, FIRST_RESOLVED_AT)));

        assertThat(resolver().resolveSeason(LEAGUE, YEAR))
                .as("the set of leaders is what counts, not the order the rows came back in")
                .isZero();

        verify(resultRepository, never()).deleteAll(any());
        verify(resultRepository, never()).save(any());
    }

    private static UserPrediction relegationPick(UUID userId, long teamApiId) {
        return UserPrediction.seasonTeamPick(userId, LEAGUE, YEAR, SeasonMarketType.WORST_RELEGATED, teamApiId);
    }

    @Test
    void aFinishedSeasonWithNoDataAtAllSettlesNothing() {
        when(competitionPort.finishedSeasonOutcome(LEAGUE, YEAR))
                .thenReturn(Optional.of(new CompetitionPort.SeasonOutcomeView(Map.of(), false, RECENTLY)));

        assertThat(resolver().resolveSeason(LEAGUE, YEAR)).isZero();

        verify(resultRepository, never()).save(any());
    }

    @Test
    void aMarketTheDataNeverDecidedIsVoidedAMonthAfterTheLastMatch() {
        when(competitionPort.finishedSeasonOutcome(LEAGUE, YEAR)).thenReturn(Optional.of(
                new CompetitionPort.SeasonOutcomeView(Map.of(), false, LONG_AGO)));
        UserPrediction scorerPick = UserPrediction.seasonPlayerPick(
                WINNER_USER, LEAGUE, YEAR, SeasonMarketType.TOP_SCORER, 7001L);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR)).thenReturn(List.of(scorerPick));

        assertThat(resolver().resolveSeason(LEAGUE, YEAR)).isEqualTo(1);

        assertThat(scorerPick.getResult()).isEqualTo(PredictionResult.VOID);
        assertThat(scorerPick.getOutcome()).isEqualTo(PredictionOutcome.VOID);
        assertThat(scorerPick.getGlobalPoints()).isZero();
        verify(resultRepository, never()).save(any());
        ArgumentCaptor<SeasonMarketVoid> markers = ArgumentCaptor.forClass(SeasonMarketVoid.class);
        verify(voidRepository, times(SeasonMarketType.values().length)).save(markers.capture());
        assertThat(markers.getAllValues()).extracting(SeasonMarketVoid::getMarketType)
                .as("every market left without a winner reads as settled, so the season row stops waiting")
                .containsExactlyInAnyOrder(SeasonMarketType.values());
    }

    @Test
    void aMarketAlreadyMarkedVoidIsNotMarkedAgain() {
        when(competitionPort.finishedSeasonOutcome(LEAGUE, YEAR)).thenReturn(Optional.of(
                new CompetitionPort.SeasonOutcomeView(Map.of(), false, LONG_AGO)));
        when(voidRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR)).thenReturn(
                java.util.Arrays.stream(SeasonMarketType.values())
                        .map(type -> SeasonMarketVoid.of(LEAGUE, YEAR, type, FIRST_RESOLVED_AT))
                        .toList());

        resolver().resolveSeason(LEAGUE, YEAR);

        verify(voidRepository, never()).save(any());
    }

    @Test
    void aWinnerThatArrivesAfterTheVoidReplacesTheMarker() {
        seasonEndedWithChampion();

        resolver().resolveSeason(LEAGUE, YEAR);

        verify(voidRepository).deleteSettled(LEAGUE, YEAR, Set.of(SeasonMarketType.COMPETITION_WINNER));
        verify(voidRepository, never()).save(any());
    }

    @Test
    void aMarketWithoutDataWaitsWhileTheMonthIsNotOver() {
        when(competitionPort.finishedSeasonOutcome(LEAGUE, YEAR)).thenReturn(Optional.of(
                new CompetitionPort.SeasonOutcomeView(Map.of(SeasonMarketType.COMPETITION_WINNER, Set.of(CHAMPION)),
                        false, RECENTLY)));
        when(groupContextPort.seasonMarketPoints(SeasonMarketType.COMPETITION_WINNER, false)).thenReturn(25);
        UserPrediction scorerPick = UserPrediction.seasonPlayerPick(
                WINNER_USER, LEAGUE, YEAR, SeasonMarketType.TOP_SCORER, 7001L);
        UserPrediction winnerPick = UserPrediction.seasonTeamPick(
                LOSER_USER, LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER, CHAMPION);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR))
                .thenReturn(List.of(scorerPick, winnerPick));
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketTypeOrderById(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER)).thenReturn(List.of());

        resolver().resolveSeason(LEAGUE, YEAR);

        assertThat(winnerPick.getResult()).isEqualTo(PredictionResult.WON);
        assertThat(scorerPick.getResult()).as("the top scorers may still arrive with the nightly sync")
                .isEqualTo(PredictionResult.PENDING);
    }
}
