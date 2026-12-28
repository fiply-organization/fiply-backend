package com.fiply.groups.internal;

import com.fiply.groups.GroupInfo;
import com.fiply.groups.GroupMemberPreview;
import com.fiply.groups.GroupRankProvider;
import com.fiply.groups.GroupRef;
import com.fiply.groups.internal.domain.Group;
import com.fiply.groups.internal.domain.GroupLeagueRow;
import com.fiply.groups.internal.domain.GroupMemberRow;
import com.fiply.groups.internal.domain.GroupRepository;
import com.fiply.groups.internal.domain.GroupSeasonMemberRepository;
import com.fiply.groups.internal.domain.PointRulesetRepository;
import com.fiply.groups.internal.port.UserDirectoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import java.util.UUID;

import static com.fiply.users.AvatarFixtures.BEARDED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupsApiImplTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID FRIEND_ID = UUID.randomUUID();

    @Mock
    GroupRepository groupRepository;

    @Mock
    GroupSeasonMemberRepository seasonMemberRepository;

    @Mock
    PointRulesetRepository pointRulesetRepository;

    @Mock
    UserDirectoryPort userDirectoryPort;

    @Mock
    GroupRankProvider rankProvider;

    @Mock
    GroupActivationQuery activationQuery;

    GroupsApiImpl groupsApi;

    @BeforeEach
    void setUp() {
        groupsApi = new GroupsApiImpl(groupRepository, seasonMemberRepository, pointRulesetRepository,
                userDirectoryPort,
                Optional.of(rankProvider), activationQuery);
    }

    @Test
    void userGroups_mapsGroupsToInfoWithTrackedLeagues() {
        UUID groupId = UUID.randomUUID();
        Group group = mock(Group.class);
        when(group.getId()).thenReturn(groupId);
        when(group.getName()).thenReturn("Ekipa z pracy");
        when(groupRepository.findGroupsByMember(USER_ID)).thenReturn(List.of(group));
        when(groupRepository.findLeaguesByGroupIds(List.of(groupId)))
                .thenReturn(List.of(new GroupLeagueRow(groupId, 1001L, 2026, OffsetDateTime.now(), null),
                        new GroupLeagueRow(groupId, 1002L, 2026, OffsetDateTime.now(), null),
                        new GroupLeagueRow(groupId, 1003L, 2025, OffsetDateTime.now(), OffsetDateTime.now())));
        when(groupRepository.findGroupIdsOwnedBy(USER_ID)).thenReturn(Set.of(groupId));
        when(groupRepository.findMembersByGroupIds(List.of(groupId)))
                .thenReturn(List.of(new GroupMemberRow(groupId, USER_ID), new GroupMemberRow(groupId, FRIEND_ID)));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                USER_ID, new UserDirectoryPort.PlayerProfile(USER_ID, "karol", null),
                FRIEND_ID, new UserDirectoryPort.PlayerProfile(FRIEND_ID, "patryk", BEARDED)));
        when(rankProvider.ranksOf(eq(USER_ID), any())).thenReturn(Map.of(groupId, 2));

        assertThat(groupsApi.userGroups(USER_ID))
                .as("a finished season stays with the group but is no longer one of its competitions")
                .containsExactly(new GroupInfo(groupId, "Ekipa z pracy", List.of(1001L, 1002L), true, 2,
                        List.of(new GroupMemberPreview(USER_ID, "karol", null),
                                new GroupMemberPreview(FRIEND_ID, "patryk", BEARDED)),
                        2));
    }

    @Test
    void userGroups_returnsEmptyLeagues_whenGroupTracksNoCompetition() {
        UUID groupId = UUID.randomUUID();
        Group group = mock(Group.class);
        when(group.getId()).thenReturn(groupId);
        when(group.getName()).thenReturn("Studia");
        when(groupRepository.findGroupsByMember(USER_ID)).thenReturn(List.of(group));
        when(groupRepository.findLeaguesByGroupIds(List.of(groupId))).thenReturn(List.of());
        when(groupRepository.findGroupIdsOwnedBy(USER_ID)).thenReturn(Set.of());
        when(groupRepository.findMembersByGroupIds(List.of(groupId)))
                .thenReturn(List.of(new GroupMemberRow(groupId, USER_ID)));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                USER_ID, new UserDirectoryPort.PlayerProfile(USER_ID, "karol", null)));
        when(rankProvider.ranksOf(eq(USER_ID), any())).thenReturn(Map.of());

        assertThat(groupsApi.userGroups(USER_ID))
                .containsExactly(new GroupInfo(groupId, "Studia", List.of(), false, 1,
                        List.of(new GroupMemberPreview(USER_ID, "karol", null)), null));
    }

    @Test
    void userGroups_returnsEmpty_withoutQueryingLeagues_whenUserHasNoGroups() {
        when(groupRepository.findGroupsByMember(USER_ID)).thenReturn(List.of());

        assertThat(groupsApi.userGroups(USER_ID)).isEmpty();
    }

    @Test
    void userGroups_previewsOnlyTheFirstFewMembersButCountsThemAll() {
        UUID groupId = UUID.randomUUID();
        List<UUID> members = List.of(USER_ID, FRIEND_ID, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        Group group = mock(Group.class);
        when(group.getId()).thenReturn(groupId);
        when(group.getName()).thenReturn("Ekipa z pracy");
        when(groupRepository.findGroupsByMember(USER_ID)).thenReturn(List.of(group));
        when(groupRepository.findLeaguesByGroupIds(List.of(groupId))).thenReturn(List.of());
        when(groupRepository.findGroupIdsOwnedBy(USER_ID)).thenReturn(Set.of());
        when(groupRepository.findMembersByGroupIds(List.of(groupId)))
                .thenReturn(members.stream().map(member -> new GroupMemberRow(groupId, member)).toList());
        when(userDirectoryPort.profiles(List.of(members.get(0), members.get(1), members.get(2))))
                .thenReturn(Map.of());
        when(rankProvider.ranksOf(eq(USER_ID), any())).thenReturn(Map.of(groupId, 4));

        GroupInfo info = groupsApi.userGroups(USER_ID).getFirst();

        assertThat(info.memberCount())
                .as("the card writes \"5 members\" while showing three avatars")
                .isEqualTo(5);
        assertThat(info.memberPreview()).extracting(GroupMemberPreview::userId)
                .containsExactly(members.get(0), members.get(1), members.get(2));
    }

    @Test
    void userGroups_leavesTheRankUnanswered_whenNothingRanksPlayers() {
        UUID groupId = UUID.randomUUID();
        Group group = mock(Group.class);
        when(group.getId()).thenReturn(groupId);
        when(group.getName()).thenReturn("Studia");
        when(groupRepository.findGroupsByMember(USER_ID)).thenReturn(List.of(group));
        when(groupRepository.findLeaguesByGroupIds(List.of(groupId))).thenReturn(List.of());
        when(groupRepository.findGroupIdsOwnedBy(USER_ID)).thenReturn(Set.of());
        when(groupRepository.findMembersByGroupIds(List.of(groupId)))
                .thenReturn(List.of(new GroupMemberRow(groupId, USER_ID)));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of());
        GroupsApiImpl withoutRanking = new GroupsApiImpl(groupRepository, seasonMemberRepository, pointRulesetRepository,
                userDirectoryPort,
                Optional.empty(), activationQuery);

        assertThat(withoutRanking.userGroups(USER_ID).getFirst().myRank())
                .as("groups keeps working on its own once whoever ranks players is somewhere else")
                .isNull();
    }

    @Test
    void groupsForUserAndLeague_namesTheGroupsWithoutAskingForAnyScoring() {
        UUID groupId = UUID.randomUUID();
        Group group = mock(Group.class);
        when(group.getId()).thenReturn(groupId);
        when(group.getName()).thenReturn("Studia");
        when(groupRepository.findGroupsByMemberAndLeague(USER_ID, 1001L)).thenReturn(List.of(group));

        assertThat(groupsApi.groupsForUserAndLeague(USER_ID, 1001L))
                .containsExactly(new GroupRef(groupId, "Studia"));
        verifyNoInteractions(pointRulesetRepository);
    }

    @Test
    void defaultRuleset_throws_whenNoneConfigured() {
        when(pointRulesetRepository.findDefault()).thenReturn(Optional.empty());

        assertThatThrownBy(groupsApi::defaultRuleset)
                .isInstanceOf(IllegalStateException.class);
    }
}
