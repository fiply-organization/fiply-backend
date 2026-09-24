package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.PredictionResult;
import com.typer.predictions.internal.domain.SeasonMarketResult;
import com.typer.predictions.internal.domain.SeasonMarketResultRepository;
import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CompetitionPort;
import com.typer.predictions.internal.port.GroupContextPort;
import com.typer.shared.events.UserPointsRecalculatedEvent;
import com.typer.shared.game.PredictionOutcome;
import com.typer.shared.game.SeasonMarketType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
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

    @Mock
    UserPredictionRepository predictionRepository;

    @Mock
    SeasonMarketResultRepository resultRepository;

    @Mock
    CompetitionPort competitionPort;

    @Mock
    GroupContextPort groupContextPort;

    @Mock
    ApplicationEventPublisher eventPublisher;

    private SeasonMarketResolver resolver() {
        return new SeasonMarketResolver(predictionRepository, resultRepository, competitionPort,
                groupContextPort, eventPublisher, CLOCK);
    }

    private void seasonEndedWithChampion() {
        when(competitionPort.finishedSeasonOutcome(LEAGUE, YEAR)).thenReturn(Optional.of(
                new CompetitionPort.SeasonOutcomeView(Map.of(SeasonMarketType.COMPETITION_WINNER, CHAMPION), false)));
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
    void hitsScoreTheRulesetPointsAndMissesScoreNothing() {
        seasonEndedWithChampion();
        aLeagueTitlePaysThirty();
        UserPrediction hit = pick(WINNER_USER, CHAMPION);
        UserPrediction miss = pick(LOSER_USER, 2002L);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR)).thenReturn(List.of(hit, miss));
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketType(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER)).thenReturn(Optional.empty());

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
                new CompetitionPort.SeasonOutcomeView(Map.of(SeasonMarketType.COMPETITION_WINNER, CHAMPION), true)));
        when(groupContextPort.seasonMarketPoints(SeasonMarketType.COMPETITION_WINNER, true)).thenReturn(20);
        UserPrediction hit = pick(WINNER_USER, CHAMPION);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR)).thenReturn(List.of(hit));
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketType(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER)).thenReturn(Optional.empty());

        resolver().resolveSeason(LEAGUE, YEAR);

        assertThat(hit.getGlobalPoints()).isEqualTo(20);
    }

    @Test
    void everyAffectedPlayerGetsAnAbsoluteTotalPublished() {
        seasonEndedWithChampion();
        aLeagueTitlePaysThirty();
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR))
                .thenReturn(List.of(pick(WINNER_USER, CHAMPION)));
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketType(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER)).thenReturn(Optional.empty());
        when(predictionRepository.sumGlobalPointsByUserId(WINNER_USER)).thenReturn(23);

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
    void runningTwiceUpdatesTheStoredResultInsteadOfAddingASecondOne() {
        seasonEndedWithChampion();
        aLeagueTitlePaysThirty();
        UserPrediction hit = pick(WINNER_USER, CHAMPION);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR)).thenReturn(List.of(hit));
        SeasonMarketResult stored = SeasonMarketResult.team(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER, 2002L, NOW.minusDays(1));
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketType(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER)).thenReturn(Optional.of(stored));

        resolver().resolveSeason(LEAGUE, YEAR);

        verify(resultRepository, never()).save(any());
        assertThat(stored.getWinningTeamApiId())
                .as("a corrected outcome overwrites the old one rather than piling up")
                .isEqualTo(CHAMPION);
        assertThat(hit.getGlobalPoints()).isEqualTo(30);
    }

    @Test
    void aMarketWithoutDataIsSkippedWhileTheRestSettle() {
        when(competitionPort.finishedSeasonOutcome(LEAGUE, YEAR)).thenReturn(Optional.of(
                new CompetitionPort.SeasonOutcomeView(Map.of(SeasonMarketType.COMPETITION_WINNER, CHAMPION), false)));
        aLeagueTitlePaysThirty();
        UserPrediction settled = pick(WINNER_USER, CHAMPION);
        UserPrediction noData = UserPrediction.seasonPlayerPick(
                LOSER_USER, LEAGUE, YEAR, SeasonMarketType.MOST_CLEAN_SHEETS_GK, 7001L);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR))
                .thenReturn(List.of(settled, noData));
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketType(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER)).thenReturn(Optional.empty());

        assertThat(resolver().resolveSeason(LEAGUE, YEAR)).isEqualTo(1);

        assertThat(noData.getResult())
                .as("clean sheets need line-ups we may not have for an old season, so the market waits")
                .isEqualTo(PredictionResult.PENDING);
    }

    @Test
    void aSeasonThatStaysPartlySettledIsNotScoredAgainOnTheNextTick() {
        when(competitionPort.finishedSeasonOutcome(LEAGUE, YEAR)).thenReturn(Optional.of(
                new CompetitionPort.SeasonOutcomeView(Map.of(SeasonMarketType.COMPETITION_WINNER, CHAMPION), false)));
        UserPrediction alreadySettled = pick(WINNER_USER, CHAMPION);
        alreadySettled.applyScoring(PredictionOutcome.HIT, PredictionResult.WON, 5, SETTLED_AT);
        UserPrediction stillWaiting = UserPrediction.seasonPlayerPick(
                LOSER_USER, LEAGUE, YEAR, SeasonMarketType.MOST_CLEAN_SHEETS_GK, 7001L);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR))
                .thenReturn(List.of(alreadySettled, stillWaiting));
        SeasonMarketResult stored = SeasonMarketResult.team(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER, CHAMPION, FIRST_RESOLVED_AT);
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketType(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER)).thenReturn(Optional.of(stored));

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
                new CompetitionPort.SeasonOutcomeView(Map.of(SeasonMarketType.COMPETITION_WINNER, CHAMPION), false)));
        aLeagueTitlePaysThirty();
        UserPrediction settledAgainstTheOldWinner = pick(WINNER_USER, CHAMPION);
        settledAgainstTheOldWinner.applyScoring(PredictionOutcome.MISS, PredictionResult.LOST, 0, SETTLED_AT);
        when(predictionRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, YEAR))
                .thenReturn(List.of(settledAgainstTheOldWinner));
        SeasonMarketResult stored = SeasonMarketResult.team(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER, CHAMPION + 1, FIRST_RESOLVED_AT);
        when(resultRepository.findByLeagueApiIdAndSeasonYearAndMarketType(
                LEAGUE, YEAR, SeasonMarketType.COMPETITION_WINNER)).thenReturn(Optional.of(stored));

        assertThat(resolver().resolveSeason(LEAGUE, YEAR))
                .as("a market whose winner changed has to reach the picks that were scored against the old one")
                .isEqualTo(1);

        assertThat(settledAgainstTheOldWinner.getResult()).isEqualTo(PredictionResult.WON);
        assertThat(stored.getResolvedAt()).isNotEqualTo(FIRST_RESOLVED_AT);
    }

    @Test
    void aFinishedSeasonWithNoDataAtAllSettlesNothing() {
        when(competitionPort.finishedSeasonOutcome(LEAGUE, YEAR))
                .thenReturn(Optional.of(new CompetitionPort.SeasonOutcomeView(Map.of(), false)));

        assertThat(resolver().resolveSeason(LEAGUE, YEAR)).isZero();

        verify(resultRepository, never()).save(any());
    }
}
