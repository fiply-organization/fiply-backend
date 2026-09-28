package com.typer.groups.internal;

import com.typer.groups.internal.domain.Group;
import com.typer.groups.internal.domain.GroupLeagueRow;
import com.typer.groups.internal.domain.GroupMember;
import com.typer.groups.internal.domain.GroupMemberRepository;
import com.typer.groups.internal.domain.GroupRepository;
import com.typer.groups.internal.port.CurrentUserPort;
import com.typer.groups.internal.port.UserDirectoryPort;
import com.typer.shared.CompetitionCalendar;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GroupQueryService {

    private final GroupRepository groupRepository;
    private final GroupMemberRepository memberRepository;
    private final UserDirectoryPort userDirectoryPort;
    private final CurrentUserPort currentUserPort;
    private final CompetitionCalendar competitionCalendar;

    @Transactional(readOnly = true)
    public GroupDetail detail(UUID groupId) {
        Group group = groupRepository.findById(groupId).orElseThrow(() -> new GroupNotFoundException(groupId));
        GroupMember me = memberRepository.findByGroupAndUserId(group, currentUserPort.currentUserId())
                .orElseThrow(() -> new GroupNotFoundException(groupId));

        List<GroupMember> members = memberRepository.findByGroup(group);
        Map<UUID, UserDirectoryPort.PlayerProfile> profiles = userDirectoryPort.profiles(
                members.stream().map(GroupMember::getUserId).toList());
        List<Long> leagues = groupRepository.findLeaguesByGroupIds(List.of(groupId)).stream()
                .map(GroupLeagueRow::leagueApiId)
                .toList();
        List<Long> inPlay = competitionCalendar.inPlay(leagues).stream().sorted().toList();
        return new GroupDetail(
                group.getId(),
                group.getName(),
                leagues,
                me.isOwner(),
                group.getInviteCode(),
                members.stream()
                        .map(member -> toMember(member, profiles.get(member.getUserId())))
                        .sorted(Comparator.comparing(GroupDetail.Member::role)
                                .thenComparing(GroupDetail.Member::joinedAt))
                        .toList(),
                inPlay,
                inPlay.isEmpty());
    }

    private static GroupDetail.Member toMember(GroupMember member, UserDirectoryPort.PlayerProfile profile) {
        return new GroupDetail.Member(
                member.getUserId(),
                profile == null ? null : profile.login(),
                profile == null ? null : profile.avatarUrl(),
                member.getRole(),
                member.getJoinedAt());
    }
}
