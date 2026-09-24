package com.typer.groups.internal;

import com.typer.groups.internal.domain.Group;
import com.typer.groups.internal.domain.GroupLeague;
import com.typer.groups.internal.domain.GroupLeagueRepository;
import com.typer.groups.internal.domain.GroupMember;
import com.typer.groups.internal.domain.GroupMemberRepository;
import com.typer.groups.internal.domain.GroupRepository;
import com.typer.groups.internal.domain.InviteCode;
import com.typer.groups.internal.domain.MemberRole;
import com.typer.groups.internal.domain.PointRuleset;
import com.typer.groups.internal.domain.PointRulesetRepository;
import com.typer.groups.internal.domain.RulesetValues;
import com.typer.groups.internal.port.CurrentUserPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GroupCommandService {

    private final GroupRepository groupRepository;
    private final GroupMemberRepository memberRepository;
    private final GroupLeagueRepository leagueRepository;
    private final PointRulesetRepository rulesetRepository;
    private final CurrentUserPort currentUserPort;
    private final Clock clock;

    @Transactional
    public UUID createGroup(String name, List<Long> leagueApiIds) {
        String trimmed = requireName(name);
        UUID userId = currentUserPort.currentUserId();
        OffsetDateTime now = OffsetDateTime.now(clock);

        Group group = groupRepository.save(Group.create(trimmed, now));
        memberRepository.save(GroupMember.join(group, userId, MemberRole.OWNER, now));
        trackLeagues(group, leagueApiIds);
        return group.getId();
    }

    @Transactional
    public void rename(UUID groupId, String name) {
        ownedGroup(groupId).rename(requireName(name));
    }

    @Transactional
    public void update(UUID groupId, String name, List<Long> leagueApiIds) {
        Group group = ownedGroup(groupId);
        group.rename(requireName(name));
        retrackLeagues(group, leagueApiIds);
    }

    @Transactional
    public void replaceLeagues(UUID groupId, List<Long> leagueApiIds) {
        retrackLeagues(ownedGroup(groupId), leagueApiIds);
    }

    @Transactional
    public JoinOutcome joinByCode(String code) {
        Group group = groupRepository.findByInviteCode(InviteCode.normalize(code))
                .orElseThrow(() -> new InvalidInviteCodeException(code));
        UUID userId = currentUserPort.currentUserId();
        if (memberRepository.findByGroupAndUserId(group, userId).isPresent()) {
            return new JoinOutcome(group.getId(), true);
        }
        memberRepository.save(GroupMember.join(group, userId, MemberRole.MEMBER, OffsetDateTime.now(clock)));
        return new JoinOutcome(group.getId(), false);
    }

    @Transactional
    public String rotateInviteCode(UUID groupId) {
        return ownedGroup(groupId).rotateInviteCode();
    }

    @Transactional
    public void leave(UUID groupId) {
        Group group = groupRepository.findById(groupId).orElseThrow(() -> new GroupNotFoundException(groupId));
        UUID userId = currentUserPort.currentUserId();
        GroupMember member = memberRepository.findByGroupAndUserId(group, userId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));
        if (member.isOwner()) {
            throw new OwnerCannotLeaveException(groupId);
        }
        memberRepository.delete(member);
    }

    @Transactional
    public void removeMember(UUID groupId, UUID memberId) {
        Group group = ownedGroup(groupId);
        if (currentUserPort.currentUserId().equals(memberId)) {
            throw new OwnerCannotLeaveException(groupId);
        }
        GroupMember member = memberRepository.findByGroupAndUserId(group, memberId)
                .orElseThrow(() -> new InvalidGroupException("Player " + memberId + " is not in this group"));
        memberRepository.delete(member);
        group.rotateInviteCode();
    }

    @Transactional
    public void handOver(UUID groupId, UUID newOwnerId) {
        Group group = ownedGroup(groupId);
        UUID userId = currentUserPort.currentUserId();
        if (userId.equals(newOwnerId)) {
            return;
        }
        GroupMember successor = memberRepository.findByGroupAndUserId(group, newOwnerId)
                .orElseThrow(() -> new InvalidGroupException("Player " + newOwnerId + " is not in this group"));
        GroupMember current = memberRepository.findByGroupAndUserId(group, userId).orElseThrow();
        current.changeRole(MemberRole.MEMBER);
        memberRepository.flush();
        successor.changeRole(MemberRole.OWNER);
    }

    @Transactional
    public void saveScoringRules(UUID groupId, RulesetValues values) {
        Group group = existingGroup(groupId);
        PointRuleset own = ownRulesetOf(group);
        if (own == null) {
            group.scoreBy(rulesetRepository.save(
                    PointRuleset.custom(group.getName(), values, OffsetDateTime.now(clock))));
            return;
        }
        own.apply(group.getName(), values);
    }

    @Transactional
    public void resetScoringRules(UUID groupId) {
        Group group = existingGroup(groupId);
        PointRuleset own = ownRulesetOf(group);
        if (own == null) {
            return;
        }
        group.scoreByDefaultRules();
        discard(own);
    }

    @Transactional
    public void dissolve(UUID groupId) {
        dissolve(ownedGroup(groupId));
    }

    @Transactional
    public void forgetMember(UUID userId) {
        memberRepository.findByUserId(userId).forEach(member -> {
            if (member.isOwner()) {
                dissolve(member.getGroup());
            } else {
                memberRepository.delete(member);
            }
        });
    }

    private void dissolve(Group group) {
        PointRuleset own = ownRulesetOf(group);
        leagueRepository.deleteByGroup(group);
        memberRepository.deleteByGroup(group);
        leagueRepository.flush();
        memberRepository.flush();
        groupRepository.delete(group);
        discard(own);
    }

    private PointRuleset ownRulesetOf(Group group) {
        PointRuleset ruleset = group.getRuleset();
        return ruleset == null || ruleset.isDefault() ? null : ruleset;
    }

    private void discard(PointRuleset ruleset) {
        if (ruleset == null) {
            return;
        }
        groupRepository.flush();
        rulesetRepository.delete(ruleset);
    }

    private Group existingGroup(UUID groupId) {
        return groupRepository.findById(groupId).orElseThrow(() -> new GroupNotFoundException(groupId));
    }

    private Group ownedGroup(UUID groupId) {
        Group group = groupRepository.findById(groupId).orElseThrow(() -> new GroupNotFoundException(groupId));
        GroupMember member = memberRepository.findByGroupAndUserId(group, currentUserPort.currentUserId())
                .orElseThrow(() -> new GroupNotFoundException(groupId));
        if (!member.isOwner()) {
            throw new NotGroupOwnerException(groupId);
        }
        return group;
    }

    private void retrackLeagues(Group group, List<Long> leagueApiIds) {
        if (leagueApiIds == null) {
            return;
        }
        leagueRepository.deleteByGroup(group);
        leagueRepository.flush();
        trackLeagues(group, leagueApiIds);
    }

    private void trackLeagues(Group group, List<Long> leagueApiIds) {
        if (leagueApiIds == null) {
            return;
        }
        Set<Long> unique = new LinkedHashSet<>(leagueApiIds);
        unique.forEach(leagueApiId -> leagueRepository.save(GroupLeague.track(group, leagueApiId)));
    }

    private static String requireName(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidGroupException("Group name is required");
        }
        return trimmed;
    }
}
