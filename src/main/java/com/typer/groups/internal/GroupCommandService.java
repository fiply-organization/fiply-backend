package com.typer.groups.internal;

import com.typer.groups.internal.domain.Group;
import com.typer.groups.internal.domain.GroupLeague;
import com.typer.groups.internal.domain.GroupLeagueRepository;
import com.typer.groups.internal.domain.GroupLeagueRow;
import com.typer.groups.internal.domain.GroupMember;
import com.typer.groups.internal.domain.GroupMemberRepository;
import com.typer.groups.internal.domain.GroupRepository;
import com.typer.groups.internal.domain.InviteCode;
import com.typer.groups.internal.domain.MemberRole;
import com.typer.groups.internal.port.CurrentUserPort;
import com.typer.shared.CompetitionCalendar;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class GroupCommandService {

    private final GroupRepository groupRepository;
    private final GroupMemberRepository memberRepository;
    private final GroupLeagueRepository leagueRepository;
    private final CurrentUserPort currentUserPort;
    private final CompetitionCalendar competitionCalendar;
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
        if (!member.isOwner()) {
            memberRepository.delete(member);
            return;
        }
        if (memberRepository.countByGroup(group) > 1) {
            throw new OwnerCannotLeaveException(groupId);
        }
        discard(group);
    }

    @Transactional
    public void removeMember(UUID groupId, UUID memberId) {
        Group group = ownedGroup(groupId);
        if (currentUserPort.currentUserId().equals(memberId)) {
            throw new OwnerCannotLeaveException(groupId);
        }
        if (!competitionCalendar.inPlay(trackedLeagues(group)).isEmpty()) {
            throw new GroupLockedException(GroupLockedException.Reason.MEMBER_REMOVAL_LOCKED,
                    "Nobody can be removed while a competition the group tracks is being played");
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
    public void forgetMember(UUID userId) {
        memberRepository.findByUserId(userId).forEach(member -> {
            if (member.isOwner()) {
                passOnOrDiscard(member);
            } else {
                memberRepository.delete(member);
            }
        });
    }

    private void passOnOrDiscard(GroupMember owner) {
        Group group = owner.getGroup();
        Optional<GroupMember> successor = memberRepository.findByGroupOrderByJoinedAtAscIdAsc(group).stream()
                .filter(member -> !member.getUserId().equals(owner.getUserId()))
                .findFirst();
        if (successor.isEmpty()) {
            discard(group);
            return;
        }
        memberRepository.delete(owner);
        memberRepository.flush();
        successor.get().changeRole(MemberRole.OWNER);
    }

    private void discard(Group group) {
        leagueRepository.deleteByGroup(group);
        memberRepository.deleteByGroup(group);
        leagueRepository.flush();
        memberRepository.flush();
        groupRepository.delete(group);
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

    private Set<Long> trackedLeagues(Group group) {
        return groupRepository.findLeaguesByGroupIds(List.of(group.getId())).stream()
                .map(GroupLeagueRow::leagueApiId)
                .collect(Collectors.toSet());
    }

    private void retrackLeagues(Group group, List<Long> leagueApiIds) {
        if (leagueApiIds == null) {
            return;
        }
        Set<Long> dropped = new HashSet<>(trackedLeagues(group));
        dropped.removeAll(leagueApiIds);
        Set<Long> droppedInPlay = competitionCalendar.inPlay(dropped);
        if (!droppedInPlay.isEmpty()) {
            throw new GroupLockedException(GroupLockedException.Reason.COMPETITION_IN_PLAY,
                    "Competitions " + droppedInPlay + " are being played and cannot leave the group until they end");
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
