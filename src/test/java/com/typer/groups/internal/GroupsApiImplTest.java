package com.typer.groups.internal;

import com.typer.groups.GroupInfo;
import com.typer.groups.GroupWithRuleset;
import com.typer.groups.internal.domain.Group;
import com.typer.groups.internal.domain.GroupLeagueRow;
import com.typer.groups.internal.domain.GroupRepository;
import com.typer.groups.internal.domain.PointRuleset;
import com.typer.groups.internal.domain.PointRulesetRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupsApiImplTest {

    private static final UUID USER_ID = UUID.randomUUID();

    @Mock
    GroupRepository groupRepository;

    @Mock
    PointRulesetRepository pointRulesetRepository;

    @InjectMocks
    GroupsApiImpl groupsApi;

    @Test
    void userGroups_mapsGroupsToInfoWithTrackedLeagues() {
        UUID groupId = UUID.randomUUID();
        Group group = mock(Group.class);
        when(group.getId()).thenReturn(groupId);
        when(group.getName()).thenReturn("Ekipa z pracy");
        when(groupRepository.findGroupsByMember(USER_ID)).thenReturn(List.of(group));
        when(groupRepository.findLeaguesByGroupIds(List.of(groupId)))
                .thenReturn(List.of(new GroupLeagueRow(groupId, 1001L), new GroupLeagueRow(groupId, 1002L)));
        when(groupRepository.findGroupIdsOwnedBy(USER_ID)).thenReturn(Set.of(groupId));

        assertThat(groupsApi.userGroups(USER_ID))
                .as("the owner flag lets the app stop somebody deleting an account that still runs a group")
                .containsExactly(new GroupInfo(groupId, "Ekipa z pracy", List.of(1001L, 1002L), true));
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

        assertThat(groupsApi.userGroups(USER_ID))
                .containsExactly(new GroupInfo(groupId, "Studia", List.of(), false));
    }

    @Test
    void userGroups_returnsEmpty_withoutQueryingLeagues_whenUserHasNoGroups() {
        when(groupRepository.findGroupsByMember(USER_ID)).thenReturn(List.of());

        assertThat(groupsApi.userGroups(USER_ID)).isEmpty();
    }

    @Test
    void groupsForUserAndLeague_usesGroupOwnRuleset_whenPresent() {
        PointRuleset ownRuleset = ruleset(6, 2, 2, 2, 2, 10);
        PointRuleset defaultRuleset = ruleset(3, 1, 1, 1, 1, 5);
        Group group = groupWithRuleset("Studia", ownRuleset);
        when(groupRepository.findGroupsByMemberAndLeague(USER_ID, 1001L)).thenReturn(List.of(group));
        when(pointRulesetRepository.findDefault()).thenReturn(Optional.of(defaultRuleset));

        List<GroupWithRuleset> result = groupsApi.groupsForUserAndLeague(USER_ID, 1001L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).ruleset().exactScore()).isEqualTo(6);
        assertThat(result.get(0).ruleset().seasonMarket()).isEqualTo(10);
    }

    @Test
    void groupsForUserAndLeague_fallsBackToDefault_whenGroupRulesetNull() {
        PointRuleset defaultRuleset = ruleset(3, 1, 1, 1, 1, 5);
        Group group = groupWithRuleset("Ekipa z pracy", null);
        when(groupRepository.findGroupsByMemberAndLeague(USER_ID, 1001L)).thenReturn(List.of(group));
        when(pointRulesetRepository.findDefault()).thenReturn(Optional.of(defaultRuleset));

        List<GroupWithRuleset> result = groupsApi.groupsForUserAndLeague(USER_ID, 1001L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).ruleset().exactScore()).isEqualTo(3);
    }

    @Test
    void defaultRuleset_throws_whenNoneConfigured() {
        when(pointRulesetRepository.findDefault()).thenReturn(Optional.empty());

        assertThatThrownBy(groupsApi::defaultRuleset)
                .isInstanceOf(IllegalStateException.class);
    }

    private static Group groupWithRuleset(String name, PointRuleset ruleset) {
        Group group = mock(Group.class);
        when(group.getId()).thenReturn(UUID.randomUUID());
        when(group.getName()).thenReturn(name);
        when(group.getRuleset()).thenReturn(ruleset);
        return group;
    }

    private static PointRuleset ruleset(int exact, int winner, int scorer, int assist, int cards, int season) {
        PointRuleset ruleset = mock(PointRuleset.class);
        when(ruleset.getExactScorePoints()).thenReturn(exact);
        when(ruleset.getWinnerPoints()).thenReturn(winner);
        when(ruleset.getScorerPoints()).thenReturn(scorer);
        when(ruleset.getAssistPoints()).thenReturn(assist);
        when(ruleset.getCardsPoints()).thenReturn(cards);
        when(ruleset.getSeasonMarketPoints()).thenReturn(season);
        when(ruleset.getOddMultiplier()).thenReturn(null);
        return ruleset;
    }
}
