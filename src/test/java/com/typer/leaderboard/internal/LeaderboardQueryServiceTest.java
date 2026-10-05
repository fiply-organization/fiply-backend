package com.typer.leaderboard.internal;

import com.typer.leaderboard.internal.port.CurrentUserPort;
import com.typer.leaderboard.internal.port.FriendsPort;
import com.typer.leaderboard.internal.port.GroupMembershipPort;
import com.typer.leaderboard.internal.port.GroupMembershipPort.GroupScope;
import com.typer.leaderboard.internal.port.PlayerTallyPort;
import com.typer.leaderboard.internal.port.PlayerTallyPort.Tally;
import com.typer.leaderboard.internal.port.UserDirectoryPort;
import com.typer.shared.game.CompetitionSeason;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeaderboardQueryServiceTest {

    private static final UUID ME = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
    private static final UUID PEER = UUID.fromString("00000000-0000-0000-0000-0000000000bb");
    private static final UUID QUIET = UUID.fromString("00000000-0000-0000-0000-0000000000cc");
    private static final UUID GROUP = UUID.fromString("00000000-0000-0000-0000-000000000fff");
    private static final CompetitionSeason LA_LIGA = new CompetitionSeason(140, 2025);
    private static final CompetitionSeason LAST_SEASON = new CompetitionSeason(140, 2024);

    @Mock
    LeaderboardStore store;

    @Mock
    UserDirectoryPort userDirectoryPort;

    @Mock
    GroupMembershipPort groupMembershipPort;

    @Mock
    FriendsPort friendsPort;

    @Mock
    PlayerTallyPort tallyPort;

    @Mock
    CurrentUserPort currentUserPort;

    private LeaderboardQueryService service() {
        return new LeaderboardQueryService(store, userDirectoryPort, groupMembershipPort, friendsPort, tallyPort,
                currentUserPort);
    }

    private void profilesResolve() {
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                ME, new UserDirectoryPort.PlayerProfile(ME, "karol", null),
                PEER, new UserDirectoryPort.PlayerProfile(PEER, "patryk", "patryk.png"),
                QUIET, new UserDirectoryPort.PlayerProfile(QUIET, "cichy", null)));
    }

    private void groupScope(CompetitionSeason chosen, GroupScope scope) {
        when(groupMembershipPort.standingScope(ME, GROUP, chosen)).thenReturn(Optional.of(scope));
    }

    @Test
    void globalStandingRanksFromTheTopAndFlagsMyRow() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(store.topScores(0, 20)).thenReturn(List.of(
                new LeaderboardStore.Entry(PEER, 42),
                new LeaderboardStore.Entry(ME, 17)));
        when(store.totalRanked()).thenReturn(2L);
        when(store.placeFor(42)).thenReturn(1);
        when(tallyPort.lifetime(anyCollection())).thenReturn(Map.of(PEER, new Tally(42, 84)));
        profilesResolve();

        Leaderboard leaderboard = service().standing(LeaderboardScope.GLOBAL, null, null, null, null, null, null);

        assertThat(leaderboard.groupId()).isNull();
        assertThat(leaderboard.rows()).hasSize(2);
        Leaderboard.Row first = leaderboard.rows().getFirst();
        assertThat(first.login()).isEqualTo("patryk");
        assertThat(first.rank()).isEqualTo(1);
        assertThat(first.points()).isEqualTo(42);
        assertThat(first.accuracy()).isEqualTo(0.5);
        assertThat(first.me()).isFalse();
        assertThat(leaderboard.rows().get(1).me()).isTrue();
        assertThat(leaderboard.rows().get(1).accuracy()).as("nothing settled yet").isNull();
        assertThat(leaderboard.nextCursor()).isNull();
    }

    @Test
    void globalStandingPagesAndKeepsCountingRanks() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(store.topScores(20, 20)).thenReturn(List.of(new LeaderboardStore.Entry(PEER, 3)));
        when(store.totalRanked()).thenReturn(50L);
        when(store.placeFor(3)).thenReturn(21);
        profilesResolve();

        Leaderboard leaderboard = service().standing(LeaderboardScope.GLOBAL, null, null, null, null, null, "20");

        assertThat(leaderboard.rows().getFirst().rank()).isEqualTo(21);
        assertThat(leaderboard.nextCursor()).isEqualTo("21");
    }

    @Test
    void levelPlayersShareAPlaceAndTheNextOneSkipsIt() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(store.topScores(0, 20)).thenReturn(List.of(
                new LeaderboardStore.Entry(PEER, 42),
                new LeaderboardStore.Entry(ME, 42),
                new LeaderboardStore.Entry(QUIET, 17)));
        when(store.totalRanked()).thenReturn(3L);
        when(store.placeFor(42)).thenReturn(1);
        profilesResolve();

        assertThat(service().standing(LeaderboardScope.GLOBAL, null, null, null, null, null, null).rows())
                .extracting(Leaderboard.Row::rank)
                .containsExactly(1, 1, 3);
    }

    @Test
    void aPageStartingInTheMiddleOfATieKeepsTheTiesPlace() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(store.topScores(20, 20)).thenReturn(List.of(
                new LeaderboardStore.Entry(ME, 30),
                new LeaderboardStore.Entry(QUIET, 29)));
        when(store.totalRanked()).thenReturn(40L);
        when(store.placeFor(30)).thenReturn(19);
        profilesResolve();

        assertThat(service().standing(LeaderboardScope.GLOBAL, null, null, null, null, null, "20").rows())
                .extracting(Leaderboard.Row::rank)
                .as("the twenty-first row is level with the two before it, so it is nineteenth")
                .containsExactly(19, 22);
    }

    @Test
    void aGroupCountsOnlyItsActiveSeasonsAndListsEveryMember() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        groupScope(null, new GroupScope(Set.of(ME, PEER, QUIET), List.of(LA_LIGA), false));
        when(tallyPort.inSeasons(anyCollection(), eq(List.of(LA_LIGA))))
                .thenReturn(Map.of(ME, new Tally(17, 40), PEER, new Tally(42, 60)));
        profilesResolve();

        Leaderboard leaderboard = service().standing(LeaderboardScope.GLOBAL, GROUP, null, null, null, null, null);

        assertThat(leaderboard.groupId()).isEqualTo(GROUP);
        assertThat(leaderboard.finished()).isFalse();
        assertThat(leaderboard.rows()).extracting(Leaderboard.Row::login)
                .containsExactly("patryk", "karol", "cichy");
        assertThat(leaderboard.rows()).extracting(Leaderboard.Row::points).containsExactly(42, 17, 0);
        assertThat(leaderboard.rows().get(2).accuracy())
                .as("a member who has not bet in the group's seasons still belongs to its standing")
                .isNull();
        verify(store, never()).topScores(anyLong(), anyInt());
        verify(store, never()).scoresOf(anyCollection());
    }

    @Test
    void levelPlayersInAGroupAreListedByAccuracyThenByTheirIdNotTheirName() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        groupScope(null, new GroupScope(Set.of(ME, PEER, QUIET), List.of(LA_LIGA), false));
        when(tallyPort.inSeasons(anyCollection(), anyCollection())).thenReturn(Map.of(
                ME, new Tally(20, 40), PEER, new Tally(20, 25), QUIET, new Tally(20, 40)));
        profilesResolve();

        List<Leaderboard.Row> rows =
                service().standing(LeaderboardScope.GLOBAL, GROUP, null, null, null, null, null).rows();

        assertThat(rows).extracting(Leaderboard.Row::login)
                .as("the better accuracy leads the tie; equal accuracy falls back to the id, which a rename "
                        + "cannot change, so karol (..aa) comes before cichy (..cc)")
                .containsExactly("patryk", "karol", "cichy");
        assertThat(rows).extracting(Leaderboard.Row::rank).containsExactly(1, 1, 1);
    }

    @Test
    void aGroupStandingOpensOnMyRowAndPagesUpward() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        groupScope(null, new GroupScope(Set.of(ME, PEER, QUIET), List.of(LA_LIGA), false));
        when(tallyPort.inSeasons(anyCollection(), anyCollection()))
                .thenReturn(Map.of(ME, new Tally(17, 40), PEER, new Tally(42, 60)));
        profilesResolve();

        Leaderboard aroundMe = service().standing(LeaderboardScope.GLOBAL, GROUP, null, null, LadderAround.ME, 1, null);

        assertThat(aroundMe.rows()).extracting(Leaderboard.Row::login).containsExactly("karol");
        assertThat(aroundMe.nextCursor()).isEqualTo("2");
        assertThat(aroundMe.previousCursor()).isEqualTo("-1");

        Leaderboard above = service().standing(LeaderboardScope.GLOBAL, GROUP, null, null, null, 1,
                aroundMe.previousCursor());

        assertThat(above.rows()).extracting(Leaderboard.Row::login).containsExactly("patryk");
        assertThat(above.rows().getFirst().rank()).isEqualTo(1);
        assertThat(above.previousCursor()).as("nothing above the top").isNull();
    }

    @Test
    void movementInAGroupComparesWithTheSameScopeAtTheLastSnapshot() {
        Instant snapshot = Instant.parse("2026-09-28T02:00:00Z");
        when(currentUserPort.currentUserId()).thenReturn(ME);
        groupScope(null, new GroupScope(Set.of(ME, PEER), List.of(LA_LIGA), false));
        when(tallyPort.inSeasons(anyCollection(), anyCollection()))
                .thenReturn(Map.of(ME, new Tally(30, 50), PEER, new Tally(20, 50)));
        when(store.snapshotTakenAt()).thenReturn(Optional.of(snapshot));
        when(tallyPort.inSeasonsSettledBefore(anyCollection(), anyCollection(), eq(snapshot)))
                .thenReturn(Map.of(ME, new Tally(10, 20), PEER, new Tally(20, 30)));
        profilesResolve();

        Leaderboard leaderboard = service().standing(LeaderboardScope.GLOBAL, GROUP, null, null, null, null, null);

        assertThat(leaderboard.rows()).extracting(Leaderboard.Row::previousRank)
                .as("I was second in the group's seasons before today's matches, now I lead")
                .containsExactly(2, 1);
    }

    @Test
    void aFinishedSeasonIsItsFrozenFinalStanding() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        groupScope(LAST_SEASON, new GroupScope(Set.of(ME, PEER), List.of(LAST_SEASON), true));
        when(tallyPort.inSeasons(anyCollection(), eq(List.of(LAST_SEASON))))
                .thenReturn(Map.of(ME, new Tally(90, 200), PEER, new Tally(70, 200)));
        profilesResolve();

        Leaderboard leaderboard = service().standing(LeaderboardScope.GLOBAL, GROUP,
                LAST_SEASON.leagueApiId(), LAST_SEASON.seasonYear(), null, null, null);

        assertThat(leaderboard.finished()).isTrue();
        assertThat(leaderboard.leagueApiId()).isEqualTo(140L);
        assertThat(leaderboard.seasonYear()).isEqualTo(2024);
        assertThat(leaderboard.rows()).extracting(Leaderboard.Row::previousRank)
                .as("a standing that no longer moves has no movement to show")
                .containsOnlyNulls();
        verify(store, never()).snapshotTakenAt();
    }

    @Test
    void aSeasonTheGroupNeverTrackedIsNotFound() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        groupScope(LAST_SEASON, new GroupScope(Set.of(ME), List.of(), false));

        assertThatThrownBy(() -> service().standing(LeaderboardScope.GLOBAL, GROUP,
                LAST_SEASON.leagueApiId(), LAST_SEASON.seasonYear(), null, null, null))
                .isInstanceOf(SeasonNotTrackedException.class);
    }

    @Test
    void groupIDoNotBelongToIsNotFoundAndNothingIsCounted() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(groupMembershipPort.standingScope(ME, GROUP, null)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().standing(LeaderboardScope.GLOBAL, GROUP, null, null, null, null, null))
                .isInstanceOf(GroupNotVisibleException.class);

        verifyNoInteractions(tallyPort);
    }

    @Test
    void aSeasonIsChosenWholeAndOnlyInsideAGroup() {
        when(currentUserPort.currentUserId()).thenReturn(ME);

        assertThatThrownBy(() -> service().standing(LeaderboardScope.GLOBAL, GROUP, 140L, null, null, null, null))
                .isInstanceOf(InvalidSeasonFilterException.class);
        assertThatThrownBy(() -> service().standing(LeaderboardScope.GLOBAL, null, 140L, 2025, null, null, null))
                .isInstanceOf(InvalidSeasonFilterException.class);
    }

    @Test
    void aCursorWeNeverIssuedIsRejected() {
        when(currentUserPort.currentUserId()).thenReturn(ME);

        assertThatThrownBy(() -> service().standing(LeaderboardScope.GLOBAL, null, null, null, null, null, "not-a-cursor"))
                .isInstanceOf(InvalidCursorException.class);
    }

    @Test
    void friendsAreMyAcceptedFriendsAndMe() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(friendsPort.friendsOf(ME)).thenReturn(Set.of(PEER, QUIET));
        when(store.scoresOf(Set.of(ME, PEER, QUIET))).thenReturn(Map.of(PEER, 42, ME, 17));
        profilesResolve();

        Leaderboard leaderboard = service().standing(LeaderboardScope.FRIENDS, null, null, null, null, null, null);

        assertThat(leaderboard.groupId()).as("the friends standing is not one group").isNull();
        assertThat(leaderboard.rows()).extracting(Leaderboard.Row::points)
                .as("a friend who has not scored sits on zero rather than disappearing")
                .containsExactly(42, 17, 0);
        verifyNoInteractions(groupMembershipPort);
    }

    @Test
    void aPlayerWithoutFriendsSeesThemselvesAlone() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(friendsPort.friendsOf(ME)).thenReturn(Set.of());
        when(store.scoresOf(Set.of(ME))).thenReturn(Map.of(ME, 17));
        profilesResolve();

        Leaderboard leaderboard = service().standing(LeaderboardScope.FRIENDS, null, null, null, null, null, null);

        assertThat(leaderboard.rows()).singleElement()
                .satisfies(row -> {
                    assertThat(row.me()).isTrue();
                    assertThat(row.rank()).isEqualTo(1);
                });
    }

    @Test
    void askingForAGroupAndForFriendsAtOnceIsRejected() {
        when(currentUserPort.currentUserId()).thenReturn(ME);

        assertThatThrownBy(() -> service().standing(LeaderboardScope.FRIENDS, GROUP, null, null, null, null, null))
                .as("silently picking one of the two would hide a client bug")
                .isInstanceOf(ConflictingScopeException.class);

        verifyNoInteractions(groupMembershipPort);
        verify(friendsPort, never()).friendsOf(any());
    }

    @Test
    void aCursorNearTheIntegerLimitPagesPastTheEndInsteadOfCrashing() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(friendsPort.friendsOf(ME)).thenReturn(Set.of(PEER));
        when(store.scoresOf(Set.of(ME, PEER))).thenReturn(Map.of(PEER, 42, ME, 17));
        profilesResolve();

        Leaderboard leaderboard = service().standing(
                LeaderboardScope.FRIENDS, null, null, null, null, null, String.valueOf(Integer.MAX_VALUE));

        assertThat(leaderboard.rows())
                .as("adding the page size to that offset overflows, and a negative bound throws")
                .isEmpty();
        assertThat(leaderboard.nextCursor()).isNull();
    }

    @Test
    void limitIsCappedSoOnePageCannotAskForEverything() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(store.topScores(0, 100)).thenReturn(List.of());
        when(store.totalRanked()).thenReturn(0L);

        service().standing(LeaderboardScope.GLOBAL, null, null, null, null, 5000, null);

        verify(store).topScores(0, 100);
    }
}
