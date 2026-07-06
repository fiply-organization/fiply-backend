package com.typer.groups.internal;

import com.typer.groups.GroupInfo;
import com.typer.groups.GroupWithRuleset;
import com.typer.groups.GroupsApi;
import com.typer.groups.RulesetPoints;
import com.typer.groups.internal.domain.Group;
import com.typer.groups.internal.domain.GroupRepository;
import com.typer.groups.internal.domain.PointRuleset;
import com.typer.groups.internal.domain.PointRulesetRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class GroupsApiImpl implements GroupsApi {

    private final GroupRepository groupRepository;
    private final PointRulesetRepository pointRulesetRepository;

    @Override
    public List<GroupInfo> userGroups(UUID userId) {
        return groupRepository.findGroupsByMember(userId).stream()
                .map(group -> new GroupInfo(group.getId(), group.getName()))
                .toList();
    }

    @Override
    public List<GroupWithRuleset> groupsForUserAndLeague(UUID userId, long leagueApiId) {
        RulesetPoints defaultRuleset = defaultRuleset();
        return groupRepository.findGroupsByMemberAndLeague(userId, leagueApiId).stream()
                .map(group -> new GroupWithRuleset(group.getId(), group.getName(), effectiveRuleset(group, defaultRuleset)))
                .toList();
    }

    @Override
    public RulesetPoints defaultRuleset() {
        return pointRulesetRepository.findDefault()
                .map(GroupsApiImpl::toRulesetPoints)
                .orElseThrow(() -> new IllegalStateException("No default point ruleset configured"));
    }

    private RulesetPoints effectiveRuleset(Group group, RulesetPoints defaultRuleset) {
        PointRuleset ruleset = group.getRuleset();
        return ruleset == null ? defaultRuleset : toRulesetPoints(ruleset);
    }

    private static RulesetPoints toRulesetPoints(PointRuleset ruleset) {
        return new RulesetPoints(
                ruleset.getExactScorePoints(),
                ruleset.getWinnerPoints(),
                ruleset.getScorerPoints(),
                ruleset.getAssistPoints(),
                ruleset.getCardsPoints(),
                ruleset.getSeasonMarketPoints(),
                ruleset.getOddMultiplier()
        );
    }
}
