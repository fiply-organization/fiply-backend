package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.PredictionResult;
import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.predictions.internal.port.GroupContextPort;
import com.typer.predictions.internal.port.UserDirectoryPort;
import com.typer.shared.game.BetType;
import com.typer.shared.game.CardsBucket;
import com.typer.shared.game.PredictionOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PredictionComparisonServiceTest {

    private static final OffsetDateTime SETTLED_AT = OffsetDateTime.parse("2026-08-01T12:00:00Z");

    private static final long FIXTURE = 555L;
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-07-06T18:30:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW.toInstant(), ZoneOffset.UTC);

    private static final UUID ME = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
    private static final UUID PEER = UUID.fromString("00000000-0000-0000-0000-0000000000bb");
    private static final UUID STRANGER = UUID.fromString("00000000-0000-0000-0000-0000000000cc");

    @Mock
    UserPredictionRepository repository;

    @Mock
    FixturePort fixturePort;

    @Mock
    GroupContextPort groupContextPort;

    @Mock
    CurrentUserPort currentUserPort;

    @Mock
    UserDirectoryPort userDirectoryPort;

    private PredictionComparisonService service() {
        return new PredictionComparisonService(repository, fixturePort, groupContextPort, currentUserPort,
                userDirectoryPort, new PredictionLock(CLOCK));
    }

    private void kickedOff() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(
                new FixturePort.FixtureView(FIXTURE, 1001L, 2026, NOW.minusMinutes(30), false, false)));
    }

    private void weArePeers() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(groupContextPort.groupPeers(ME)).thenReturn(Set.of(ME, PEER));
    }

    private void profilesResolve() {
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                ME, new UserDirectoryPort.PlayerProfile(ME, "karol", null),
                PEER, new UserDirectoryPort.PlayerProfile(PEER, "patryk", "patryk.png")));
    }

    private static UserPrediction settledScore(UUID userId, int home, int away, PredictionOutcome outcome, int points) {
        UserPrediction prediction = UserPrediction.exactScore(userId, FIXTURE, home, away);
        prediction.applyScoring(outcome, points > 0 ? PredictionResult.WON : PredictionResult.LOST, points, 4, SETTLED_AT);
        return prediction;
    }

    @Test
    void beforeKickoff_refusesEvenForSomeoneFromMyGroup() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(
                new FixturePort.FixtureView(FIXTURE, 1001L, 2026, NOW.plusHours(2), true, false)));

        assertThatThrownBy(() -> service().compare(FIXTURE, PEER))
                .isInstanceOf(PredictionsNotVisibleException.class);

        verify(repository, never()).findByUserIdAndFixtureApiId(PEER, FIXTURE);
        verify(groupContextPort, never()).groupPeers(ME);
    }

    @Test
    void aPostponedMatch_refusesBecauseBettingOpensAgainOnceItHasANewDate() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(
                new FixturePort.FixtureView(FIXTURE, 1001L, 2026, NOW.plusHours(2), false, true)));

        assertThatThrownBy(() -> service().compare(FIXTURE, PEER))
                .isInstanceOf(PredictionsNotVisibleException.class);

        verify(repository, never()).findByUserIdAndFixtureApiId(PEER, FIXTURE);
    }

    @Test
    void someoneOutsideMyGroups_isNotFoundAndIsNeverRead() {
        kickedOff();
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(groupContextPort.groupPeers(ME)).thenReturn(Set.of(ME, PEER));

        assertThatThrownBy(() -> service().compare(FIXTURE, STRANGER))
                .isInstanceOf(UserNotVisibleException.class);

        verify(repository, never()).findByUserIdAndFixtureApiId(STRANGER, FIXTURE);
    }

    @Test
    void unknownFixture_isReportedBeforeAnythingElseHappens() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().compare(FIXTURE, PEER))
                .isInstanceOf(FixtureNotFoundException.class);

        verify(groupContextPort, never()).groupPeers(any());
    }

    @Test
    void settledMatch_putsTheTappedPlayerOnTheLeftAndMeOnTheRight() {
        kickedOff();
        weArePeers();
        profilesResolve();
        when(repository.findByUserIdAndFixtureApiId(PEER, FIXTURE)).thenReturn(List.of(
                settledScore(PEER, 3, 1, PredictionOutcome.EXACT_HIT, 3)));
        when(repository.findByUserIdAndFixtureApiId(ME, FIXTURE)).thenReturn(List.of(
                settledScore(ME, 1, 1, PredictionOutcome.MISS, 0)));
        when(fixturePort.playerNames(anyLong(), anyCollection())).thenReturn(Map.of());

        PredictionComparison comparison = service().compare(FIXTURE, PEER);

        assertThat(comparison.locked()).isTrue();
        assertThat(comparison.left().userId()).isEqualTo(PEER);
        assertThat(comparison.left().login()).isEqualTo("patryk");
        assertThat(comparison.left().avatar()).isEqualTo("patryk.png");
        assertThat(comparison.left().points()).isEqualTo(3);
        assertThat(comparison.right().userId()).isEqualTo(ME);
        assertThat(comparison.right().points()).isZero();

        assertThat(comparison.rows()).hasSize(1);
        PredictionComparison.Row row = comparison.rows().getFirst();
        assertThat(row.betType()).isEqualTo(BetType.EXACT_SCORE);
        assertThat(row.left().homeGoals()).isEqualTo(3);
        assertThat(row.left().outcome()).isEqualTo(PredictionOutcome.EXACT_HIT);
        assertThat(row.left().points()).isEqualTo(3);
        assertThat(row.right().homeGoals()).isEqualTo(1);
        assertThat(row.right().outcome()).isEqualTo(PredictionOutcome.MISS);
    }

    @Test
    void liveMatch_hasNoPointsOnEitherSideYet() {
        kickedOff();
        weArePeers();
        profilesResolve();
        when(repository.findByUserIdAndFixtureApiId(PEER, FIXTURE))
                .thenReturn(List.of(UserPrediction.exactScore(PEER, FIXTURE, 3, 1)));
        when(repository.findByUserIdAndFixtureApiId(ME, FIXTURE))
                .thenReturn(List.of(UserPrediction.exactScore(ME, FIXTURE, 1, 1)));
        when(fixturePort.playerNames(anyLong(), anyCollection())).thenReturn(Map.of());

        PredictionComparison comparison = service().compare(FIXTURE, PEER);

        assertThat(comparison.left().points()).as("scoring only runs on FINISHED").isNull();
        assertThat(comparison.right().points()).isNull();
        assertThat(comparison.rows().getFirst().left().points()).isNull();
        assertThat(comparison.rows().getFirst().left().outcome()).isNull();
    }

    @Test
    void marketOnlyOneSideBetOn_stillGetsARowWithTheOtherSideEmpty() {
        kickedOff();
        weArePeers();
        profilesResolve();
        when(repository.findByUserIdAndFixtureApiId(PEER, FIXTURE)).thenReturn(List.of(
                UserPrediction.exactScore(PEER, FIXTURE, 3, 1),
                UserPrediction.cards(PEER, FIXTURE, CardsBucket.FIVE_OR_MORE)));
        when(repository.findByUserIdAndFixtureApiId(ME, FIXTURE)).thenReturn(List.of(
                UserPrediction.exactScore(ME, FIXTURE, 1, 1)));
        when(fixturePort.playerNames(anyLong(), anyCollection())).thenReturn(Map.of());

        PredictionComparison comparison = service().compare(FIXTURE, PEER);

        assertThat(comparison.rows()).extracting(PredictionComparison.Row::betType)
                .containsExactly(BetType.EXACT_SCORE, BetType.CARDS);
        PredictionComparison.Row cards = comparison.rows().get(1);
        assertThat(cards.left().cardsBucket()).isEqualTo(CardsBucket.FIVE_OR_MORE);
        assertThat(cards.right()).as("I did not bet on cards").isNull();
        assertThat(comparison.left().betsPlaced()).isEqualTo(2);
        assertThat(comparison.right().betsPlaced()).isEqualTo(1);
    }

    @Test
    void marketNeitherSideBetOn_isSkipped() {
        kickedOff();
        weArePeers();
        profilesResolve();
        when(repository.findByUserIdAndFixtureApiId(PEER, FIXTURE))
                .thenReturn(List.of(UserPrediction.exactScore(PEER, FIXTURE, 3, 1)));
        when(repository.findByUserIdAndFixtureApiId(ME, FIXTURE))
                .thenReturn(List.of(UserPrediction.exactScore(ME, FIXTURE, 1, 1)));
        when(fixturePort.playerNames(anyLong(), anyCollection())).thenReturn(Map.of());

        assertThat(service().compare(FIXTURE, PEER).rows())
                .extracting(PredictionComparison.Row::betType)
                .doesNotContain(BetType.SCORER, BetType.ASSIST, BetType.CARDS);
    }

    @Test
    void playerPicksCarryResolvedNames() {
        kickedOff();
        weArePeers();
        profilesResolve();
        when(repository.findByUserIdAndFixtureApiId(PEER, FIXTURE))
                .thenReturn(List.of(UserPrediction.scorer(PEER, FIXTURE, 7001L)));
        when(repository.findByUserIdAndFixtureApiId(ME, FIXTURE)).thenReturn(List.of());
        when(fixturePort.playerNames(anyLong(), anyCollection())).thenReturn(Map.of(7001L, "R. Lewandowski"));

        PredictionComparison.Row row = service().compare(FIXTURE, PEER).rows().getFirst();

        assertThat(row.betType()).isEqualTo(BetType.SCORER);
        assertThat(row.left().player().id()).isEqualTo(7001L);
        assertThat(row.left().player().name()).isEqualTo("R. Lewandowski");
    }
}
