package com.typer.leaderboard.internal;

import com.typer.leaderboard.internal.port.CurrentUserPort;
import com.typer.leaderboard.internal.port.FriendsPort;
import com.typer.leaderboard.internal.port.GroupMembershipPort;
import com.typer.leaderboard.internal.port.UserDirectoryPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeaderboardQueryServiceTest {

    private static final UUID ME = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
    private static final UUID PEER = UUID.fromString("00000000-0000-0000-0000-0000000000bb");
    private static final UUID QUIET = UUID.fromString("00000000-0000-0000-0000-0000000000cc");
    private static final UUID GROUP = UUID.fromString("00000000-0000-0000-0000-000000000fff");

    @Mock
    LeaderboardStore store;

    @Mock
    UserDirectoryPort userDirectoryPort;

    @Mock
    GroupMembershipPort groupMembershipPort;

    @Mock
    FriendsPort friendsPort;

    @Mock
    CurrentUserPort currentUserPort;

    private LeaderboardQueryService service() {
        return new LeaderboardQueryService(store, userDirectoryPort, groupMembershipPort, friendsPort, currentUserPort);
    }

    private void profilesResolve() {
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                ME, new UserDirectoryPort.PlayerProfile(ME, "karol", null),
                PEER, new UserDirectoryPort.PlayerProfile(PEER, "patryk", "patryk.png"),
                QUIET, new UserDirectoryPort.PlayerProfile(QUIET, "cichy", null)));
    }

    @Test
    void globalStandingRanksFromTheTopAndFlagsMyRow() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(store.topScores(0, 20)).thenReturn(List.of(
                new LeaderboardStore.Entry(PEER, 42),
                new LeaderboardStore.Entry(ME, 17)));
        when(store.totalRanked()).thenReturn(2L);
        when(store.placeFor(42)).thenReturn(1);
        profilesResolve();

        Leaderboard leaderboard = service().standing(LeaderboardScope.GLOBAL, null, null, null);

        assertThat(leaderboard.groupId()).isNull();
        assertThat(leaderboard.rows()).hasSize(2);
        assertThat(leaderboard.rows().getFirst().login()).isEqualTo("patryk");
        assertThat(leaderboard.rows().getFirst().rank()).isEqualTo(1);
        assertThat(leaderboard.rows().getFirst().points()).isEqualTo(42);
        assertThat(leaderboard.rows().getFirst().me()).isFalse();
        assertThat(leaderboard.rows().get(1).me()).isTrue();
        assertThat(leaderboard.nextCursor()).isNull();
    }

    @Test
    void globalStandingPagesAndKeepsCountingRanks() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(store.topScores(20, 20)).thenReturn(List.of(new LeaderboardStore.Entry(PEER, 3)));
        when(store.totalRanked()).thenReturn(50L);
        when(store.placeFor(3)).thenReturn(21);
        profilesResolve();

        Leaderboard leaderboard = service().standing(LeaderboardScope.GLOBAL, null, null, "20");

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

        assertThat(service().standing(LeaderboardScope.GLOBAL, null, null, null).rows())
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

        assertThat(service().standing(LeaderboardScope.GLOBAL, null, null, "20").rows())
                .extracting(Leaderboard.Row::rank)
                .as("the twenty-first row is level with the two before it, so it is nineteenth")
                .containsExactly(19, 22);
    }

    @Test
    void groupStandingListsEveryMemberIncludingThoseWithoutAnyPoints() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(groupMembershipPort.isMember(ME, GROUP)).thenReturn(true);
        when(groupMembershipPort.membersOf(GROUP)).thenReturn(Set.of(ME, PEER, QUIET));
        when(store.scoresOf(anyCollection())).thenReturn(Map.of(ME, 17, PEER, 42));
        profilesResolve();

        Leaderboard leaderboard = service().standing(LeaderboardScope.GLOBAL, GROUP, null, null);

        assertThat(leaderboard.groupId()).isEqualTo(GROUP);
        assertThat(leaderboard.rows()).extracting(Leaderboard.Row::login)
                .containsExactly("patryk", "karol", "cichy");
        assertThat(leaderboard.rows().get(2).points())
                .as("a member who has never scored still belongs to the group standing")
                .isZero();
        verify(store, never()).topScores(anyLong(), anyInt());
    }

    @Test
    void groupIDoNotBelongToIsNotFoundAndItsMembersAreNeverRead() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(groupMembershipPort.isMember(ME, GROUP)).thenReturn(false);

        assertThatThrownBy(() -> service().standing(LeaderboardScope.GLOBAL, GROUP, null, null))
                .isInstanceOf(GroupNotVisibleException.class);

        verify(groupMembershipPort, never()).membersOf(GROUP);
    }

    @Test
    void aCursorWeNeverIssuedIsRejected() {
        when(currentUserPort.currentUserId()).thenReturn(ME);

        assertThatThrownBy(() -> service().standing(LeaderboardScope.GLOBAL, null, null, "not-a-cursor"))
                .isInstanceOf(InvalidCursorException.class);
    }

    @Test
    void friendsAreMyAcceptedFriendsAndMe() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(friendsPort.friendsOf(ME)).thenReturn(Set.of(PEER, QUIET));
        when(store.scoresOf(Set.of(ME, PEER, QUIET))).thenReturn(Map.of(PEER, 42, ME, 17));
        profilesResolve();

        Leaderboard leaderboard = service().standing(LeaderboardScope.FRIENDS, null, null, null);

        assertThat(leaderboard.groupId()).as("the friends standing is not one group").isNull();
        assertThat(leaderboard.rows()).extracting(Leaderboard.Row::points)
                .as("a friend who has not scored sits on zero rather than disappearing")
                .containsExactly(42, 17, 0);
        verify(groupMembershipPort, never()).membersOf(any());
    }

    @Test
    void aPlayerWithoutFriendsSeesThemselvesAlone() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(friendsPort.friendsOf(ME)).thenReturn(Set.of());
        when(store.scoresOf(Set.of(ME))).thenReturn(Map.of(ME, 17));
        profilesResolve();

        Leaderboard leaderboard = service().standing(LeaderboardScope.FRIENDS, null, null, null);

        assertThat(leaderboard.rows()).singleElement()
                .satisfies(row -> {
                    assertThat(row.me()).isTrue();
                    assertThat(row.rank()).isEqualTo(1);
                });
    }

    @Test
    void askingForAGroupAndForFriendsAtOnceIsRejected() {
        when(currentUserPort.currentUserId()).thenReturn(ME);

        assertThatThrownBy(() -> service().standing(LeaderboardScope.FRIENDS, GROUP, null, null))
                .as("silently picking one of the two would hide a client bug")
                .isInstanceOf(ConflictingScopeException.class);

        verify(groupMembershipPort, never()).membersOf(GROUP);
        verify(friendsPort, never()).friendsOf(ME);
    }

    @Test
    void aCursorNearTheIntegerLimitPagesPastTheEndInsteadOfCrashing() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
        when(friendsPort.friendsOf(ME)).thenReturn(Set.of(PEER));
        when(store.scoresOf(Set.of(ME, PEER))).thenReturn(Map.of(PEER, 42, ME, 17));
        profilesResolve();

        Leaderboard leaderboard = service().standing(
                LeaderboardScope.FRIENDS, null, null, String.valueOf(Integer.MAX_VALUE));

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

        service().standing(LeaderboardScope.GLOBAL, null, 5000, null);

        verify(store).topScores(0, 100);
    }
}
