package com.typer.predictions.internal;

import com.typer.groups.RulesetPoints;
import com.typer.predictions.internal.domain.PredictionResult;
import com.typer.predictions.internal.domain.UserPointsTotal;
import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.predictions.internal.port.GroupContextPort;
import com.typer.predictions.internal.port.UserDirectoryPort;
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
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MatchRankingServiceTest {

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

    private MatchRankingService service() {
        return new MatchRankingService(repository, fixturePort, groupContextPort, currentUserPort,
                userDirectoryPort, new PredictionLock(CLOCK));
    }

    private void kickedOff() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(
                new FixturePort.FixtureView(FIXTURE, 1001L, 2026, NOW.minusMinutes(30), false, false)));
    }

    private void iPlayed() {
        when(repository.findByUserIdAndFixtureApiId(ME, FIXTURE))
                .thenReturn(List.of(UserPrediction.exactScore(ME, FIXTURE, 3, 1)));
    }

    private static UserPrediction scored(UUID userId, int points) {
        UserPrediction prediction = UserPrediction.exactScore(userId, FIXTURE, 3, 1);
        prediction.applyScoring(PredictionOutcome.EXACT_HIT, PredictionResult.WON, points, 4, SETTLED_AT);
        return prediction;
    }

    @Test
    void whileTheMatchIsOn_rowsCarryThePointsBankedSoFarAndAreOrderedByThem() {
        kickedOff();
        when(currentUserPort.currentUserId()).thenReturn(ME);
        iPlayed();
        when(groupContextPort.groupPeers(ME)).thenReturn(Set.of(ME, PEER));
        when(repository.findByFixtureApiIdAndUserIdIn(FIXTURE, Set.of(ME, PEER))).thenReturn(List.of(
                UserPrediction.exactScore(ME, FIXTURE, 5, 0),
                UserPrediction.exactScore(PEER, FIXTURE, 1, 0),
                UserPrediction.scorer(PEER, FIXTURE, 7001L)));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                ME, new UserDirectoryPort.PlayerProfile(ME, "karol", null),
                PEER, new UserDirectoryPort.PlayerProfile(PEER, "patryk", null)));
        when(fixturePort.matchTruth(FIXTURE)).thenReturn(Optional.of(new FixturePort.MatchTruth(
                1, 0, Set.of(7001L), Set.of(), CardsBucket.NONE)));
        when(groupContextPort.defaultRuleset()).thenReturn(
                new RulesetPoints(3, 1, 1, 1, 1, null));

        MatchRanking ranking = service().ranking(FIXTURE, null, null);

        assertThat(ranking.rows()).extracting(MatchRanking.Row::login, MatchRanking.Row::livePoints)
                .as("1:0 makes patryk's exact bet worth three and karol's 5:0 worth one for the home win, "
                        + "so the order follows the live number rather than the settled zeros")
                .containsExactly(org.assertj.core.api.Assertions.tuple("patryk", 3),
                        org.assertj.core.api.Assertions.tuple("karol", 1));
        assertThat(ranking.rows()).extracting(MatchRanking.Row::points)
                .as("nothing is settled yet, so the authoritative number stays zero")
                .containsOnly(0);
    }

    @Test
    void whileTheMatchIsOn_aScorerWhoAlreadyScoredIsNotCountedYet() {
        kickedOff();
        when(currentUserPort.currentUserId()).thenReturn(ME);
        iPlayed();
        when(groupContextPort.groupPeers(ME)).thenReturn(Set.of(ME));
        when(repository.findByFixtureApiIdAndUserIdIn(FIXTURE, Set.of(ME)))
                .thenReturn(List.of(UserPrediction.scorer(ME, FIXTURE, 7001L)));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                ME, new UserDirectoryPort.PlayerProfile(ME, "karol", null)));
        when(fixturePort.matchTruth(FIXTURE)).thenReturn(Optional.of(new FixturePort.MatchTruth(
                1, 0, Set.of(7001L), Set.of(), CardsBucket.NONE)));
        when(groupContextPort.defaultRuleset()).thenReturn(
                new RulesetPoints(3, 1, 1, 1, 1, null));

        MatchRanking ranking = service().ranking(FIXTURE, null, null);

        assertThat(ranking.rows()).singleElement()
                .extracting(MatchRanking.Row::livePoints)
                .as("match events only arrive at full time, so a scorer set is not something we can trust "
                        + "mid-match; counting it would award points we might have to take back")
                .isEqualTo(0);
    }

    @Test
    void onceSettled_theLiveNumberDisappearsSoOnlyOneOfThemIsEverAuthoritative() {
        kickedOff();
        when(currentUserPort.currentUserId()).thenReturn(ME);
        iPlayed();
        when(groupContextPort.groupPeers(ME)).thenReturn(Set.of(ME));
        when(repository.findByFixtureApiIdAndUserIdIn(FIXTURE, Set.of(ME))).thenReturn(List.of(scored(ME, 3)));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                ME, new UserDirectoryPort.PlayerProfile(ME, "karol", null)));
        when(repository.sumGlobalPointsByUserIds(Set.of(ME))).thenReturn(List.of(new UserPointsTotal(ME, 3L)));
        when(repository.findUsersSettledOutsideFixture(Set.of(ME), FIXTURE)).thenReturn(Set.of(ME));

        MatchRanking ranking = service().ranking(FIXTURE, null, null);

        assertThat(ranking.rows()).singleElement().satisfies(row -> {
            assertThat(row.livePoints()).isNull();
            assertThat(row.points()).isEqualTo(3);
        });
        verify(fixturePort, never()).matchTruth(FIXTURE);
    }

    @Test
    void beforeKickoff_nobodyIsListed() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(
                new FixturePort.FixtureView(FIXTURE, 1001L, 2026, NOW.plusHours(2), true, false)));

        MatchRanking ranking = service().ranking(FIXTURE, null, null);

        assertThat(ranking.locked()).isFalse();
        assertThat(ranking.rows()).isEmpty();
        verify(groupContextPort, never()).groupPeers(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void playerWhoPlacedNoBet_getsAnEmptyListRatherThanOtherPeopleResults() {
        kickedOff();
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(repository.findByUserIdAndFixtureApiId(ME, FIXTURE)).thenReturn(List.of());

        MatchRanking ranking = service().ranking(FIXTURE, null, null);

        assertThat(ranking.locked()).isTrue();
        assertThat(ranking.rows()).isEmpty();
        verify(repository, never()).findByFixtureApiIdAndUserIdIn(eq(FIXTURE), anyCollection());
    }

    @Test
    void onlyPeopleSharingAGroupAreEvenQueried() {
        kickedOff();
        when(currentUserPort.currentUserId()).thenReturn(ME);
        iPlayed();
        when(groupContextPort.groupPeers(ME)).thenReturn(Set.of(ME, PEER));
        when(repository.findByFixtureApiIdAndUserIdIn(FIXTURE, Set.of(ME, PEER)))
                .thenReturn(List.of(scored(ME, 3), scored(PEER, 1)));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                ME, new UserDirectoryPort.PlayerProfile(ME, "karol", null),
                PEER, new UserDirectoryPort.PlayerProfile(PEER, "patryk", "avatar.png")));

        MatchRanking ranking = service().ranking(FIXTURE, null, null);

        assertThat(ranking.rows()).extracting(MatchRanking.Row::userId).doesNotContain(STRANGER);
        verify(repository).findByFixtureApiIdAndUserIdIn(FIXTURE, Set.of(ME, PEER));
    }

    @Test
    void rowsAreOrderedByPointsAndCarryProfileData() {
        kickedOff();
        when(currentUserPort.currentUserId()).thenReturn(ME);
        iPlayed();
        when(groupContextPort.groupPeers(ME)).thenReturn(Set.of(ME, PEER));
        when(repository.findByFixtureApiIdAndUserIdIn(FIXTURE, Set.of(ME, PEER)))
                .thenReturn(List.of(scored(ME, 1), scored(PEER, 3)));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                ME, new UserDirectoryPort.PlayerProfile(ME, "karol", null),
                PEER, new UserDirectoryPort.PlayerProfile(PEER, "patryk", "avatar.png")));

        MatchRanking ranking = service().ranking(FIXTURE, null, null);

        assertThat(ranking.rows()).hasSize(2);
        MatchRanking.Row first = ranking.rows().getFirst();
        assertThat(first.login()).isEqualTo("patryk");
        assertThat(first.avatar()).isEqualTo("avatar.png");
        assertThat(first.rank()).isEqualTo(1);
        assertThat(first.points()).isEqualTo(3);
        assertThat(first.betsTotal()).isEqualTo(4);
        assertThat(first.me()).isFalse();
        assertThat(first.trend())
                .as("neither player has a settled bet outside this match, so both are new to the standing")
                .isEqualTo(MatchRanking.Trend.NEW);

        MatchRanking.Row second = ranking.rows().get(1);
        assertThat(second.rank()).isEqualTo(2);
        assertThat(second.me()).isTrue();
    }

    @Test
    void thisMatchMovingSomebodyAheadShowsAsUpAndDown() {
        kickedOff();
        when(currentUserPort.currentUserId()).thenReturn(ME);
        iPlayed();
        when(groupContextPort.groupPeers(ME)).thenReturn(Set.of(ME, PEER));
        when(repository.findByFixtureApiIdAndUserIdIn(FIXTURE, Set.of(ME, PEER)))
                .thenReturn(List.of(scored(ME, 0), scored(PEER, 6)));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                ME, new UserDirectoryPort.PlayerProfile(ME, "karol", null),
                PEER, new UserDirectoryPort.PlayerProfile(PEER, "patryk", null)));
        when(repository.findUsersSettledOutsideFixture(anyCollection(), eq(FIXTURE)))
                .thenReturn(Set.of(ME, PEER));
        when(repository.sumGlobalPointsByUserIds(anyCollection())).thenReturn(List.of(
                new UserPointsTotal(ME, 10L), new UserPointsTotal(PEER, 12L)));

        Map<UUID, MatchRanking.Trend> trends = service().ranking(FIXTURE, null, null).rows().stream()
                .collect(java.util.stream.Collectors.toMap(MatchRanking.Row::userId, MatchRanking.Row::trend));

        assertThat(trends.get(PEER))
                .as("without this match they had 6 against my 10, so the six points overtook me")
                .isEqualTo(MatchRanking.Trend.UP);
        assertThat(trends.get(ME)).isEqualTo(MatchRanking.Trend.DOWN);
    }

    @Test
    void scoringNothingWhileNobodyPassesYouIsSame() {
        kickedOff();
        when(currentUserPort.currentUserId()).thenReturn(ME);
        iPlayed();
        when(groupContextPort.groupPeers(ME)).thenReturn(Set.of(ME, PEER));
        when(repository.findByFixtureApiIdAndUserIdIn(FIXTURE, Set.of(ME, PEER)))
                .thenReturn(List.of(scored(ME, 0), scored(PEER, 1)));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                ME, new UserDirectoryPort.PlayerProfile(ME, "karol", null),
                PEER, new UserDirectoryPort.PlayerProfile(PEER, "patryk", null)));
        when(repository.findUsersSettledOutsideFixture(anyCollection(), eq(FIXTURE)))
                .thenReturn(Set.of(ME, PEER));
        when(repository.sumGlobalPointsByUserIds(anyCollection())).thenReturn(List.of(
                new UserPointsTotal(ME, 30L), new UserPointsTotal(PEER, 6L)));

        Map<UUID, MatchRanking.Trend> trends = service().ranking(FIXTURE, null, null).rows().stream()
                .collect(java.util.stream.Collectors.toMap(MatchRanking.Row::userId, MatchRanking.Row::trend));

        assertThat(trends).containsOnlyKeys(ME, PEER)
                .containsValues(MatchRanking.Trend.SAME);
    }

    @Test
    void anUnsettledMatchLeavesTheTrendUnknown() {
        kickedOff();
        when(currentUserPort.currentUserId()).thenReturn(ME);
        iPlayed();
        when(groupContextPort.groupPeers(ME)).thenReturn(Set.of(ME, PEER));
        when(repository.findByFixtureApiIdAndUserIdIn(FIXTURE, Set.of(ME, PEER)))
                .thenReturn(List.of(UserPrediction.exactScore(ME, FIXTURE, 3, 1),
                        UserPrediction.exactScore(PEER, FIXTURE, 2, 2)));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                ME, new UserDirectoryPort.PlayerProfile(ME, "karol", null),
                PEER, new UserDirectoryPort.PlayerProfile(PEER, "patryk", null)));

        MatchRanking ranking = service().ranking(FIXTURE, null, null);

        assertThat(ranking.rows()).extracting(MatchRanking.Row::trend)
                .as("nothing has moved until the match is settled, and null says so")
                .containsOnlyNulls();
        verify(repository, never()).sumGlobalPointsByUserIds(anyCollection());
    }

    @Test
    void pagingWalksTheRankingAndStopsOnTheLastPage() {
        kickedOff();
        when(currentUserPort.currentUserId()).thenReturn(ME);
        iPlayed();
        when(groupContextPort.groupPeers(ME)).thenReturn(Set.of(ME, PEER));
        when(repository.findByFixtureApiIdAndUserIdIn(eq(FIXTURE), anyCollection()))
                .thenReturn(List.of(scored(ME, 1), scored(PEER, 3)));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                ME, new UserDirectoryPort.PlayerProfile(ME, "karol", null),
                PEER, new UserDirectoryPort.PlayerProfile(PEER, "patryk", null)));

        MatchRanking firstPage = service().ranking(FIXTURE, 1, null);
        assertThat(firstPage.rows()).hasSize(1);
        assertThat(firstPage.nextCursor()).isEqualTo("1");

        MatchRanking secondPage = service().ranking(FIXTURE, 1, firstPage.nextCursor());
        assertThat(secondPage.rows()).hasSize(1);
        assertThat(secondPage.rows().getFirst().rank()).as("rank keeps counting across pages").isEqualTo(2);
        assertThat(secondPage.nextCursor()).isNull();
    }

    @Test
    void aCursorWeNeverIssuedIsRejected() {
        kickedOff();
        when(currentUserPort.currentUserId()).thenReturn(ME);
        iPlayed();
        when(groupContextPort.groupPeers(ME)).thenReturn(Set.of(ME));
        when(repository.findByFixtureApiIdAndUserIdIn(eq(FIXTURE), anyCollection()))
                .thenReturn(List.of(scored(ME, 1)));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                ME, new UserDirectoryPort.PlayerProfile(ME, "karol", null)));

        assertThatThrownBy(() -> service().ranking(FIXTURE, null, "not-a-cursor"))
                .isInstanceOf(InvalidCursorException.class);
    }

    @Test
    void playerInNoGroupSeesNobody() {
        kickedOff();
        when(currentUserPort.currentUserId()).thenReturn(ME);
        iPlayed();
        when(groupContextPort.groupPeers(ME)).thenReturn(Set.of());

        assertThat(service().ranking(FIXTURE, null, null).rows()).isEmpty();
    }

    @Test
    void unknownFixture_isReportedAsNotFound() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().ranking(FIXTURE, null, null))
                .isInstanceOf(FixtureNotFoundException.class);
    }
}
