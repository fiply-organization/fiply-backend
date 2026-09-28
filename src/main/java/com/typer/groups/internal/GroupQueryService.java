package com.typer.groups.internal;

import com.typer.groups.internal.domain.Group;
import com.typer.groups.internal.domain.GroupLeagueRow;
import com.typer.groups.internal.domain.GroupMember;
import com.typer.groups.internal.domain.GroupMemberRepository;
import com.typer.groups.internal.domain.GroupRepository;
import com.typer.groups.internal.port.CurrentUserPort;
import com.typer.groups.internal.port.UserDirectoryPort;
import com.typer.shared.CompetitionCalendar;
import com.typer.shared.CompetitionCalendar.Phase;
import com.typer.shared.CompetitionCalendar.SeasonFacts;
import com.typer.shared.game.CompetitionSeason;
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
        List<GroupLeagueRow> tracked = groupRepository.findLeaguesByGroupIds(List.of(groupId));
        Map<CompetitionSeason, SeasonFacts> facts = competitionCalendar.facts(
                tracked.stream().map(GroupLeagueRow::season).toList());
        List<GroupDetail.TrackedSeason> seasons = tracked.stream()
                .map(row -> trackedSeason(row, facts.get(row.season())))
                .sorted(Comparator.comparing((GroupDetail.TrackedSeason season) ->
                                season.status() == GroupDetail.SeasonStatus.FINISHED)
                        .thenComparing(Comparator.comparingInt(GroupDetail.TrackedSeason::seasonYear).reversed())
                        .thenComparingLong(GroupDetail.TrackedSeason::leagueApiId))
                .toList();
        List<Long> active = seasons.stream()
                .filter(season -> season.status() != GroupDetail.SeasonStatus.FINISHED)
                .map(GroupDetail.TrackedSeason::leagueApiId)
                .sorted()
                .toList();
        List<Long> inPlay = seasons.stream()
                .filter(season -> season.status() == GroupDetail.SeasonStatus.IN_PLAY)
                .map(GroupDetail.TrackedSeason::leagueApiId)
                .sorted()
                .toList();
        return new GroupDetail(
                group.getId(),
                group.getName(),
                active,
                me.isOwner(),
                group.getInviteCode(),
                members.stream()
                        .map(member -> toMember(member, profiles.get(member.getUserId())))
                        .sorted(Comparator.comparing(GroupDetail.Member::role)
                                .thenComparing(GroupDetail.Member::joinedAt))
                        .toList(),
                inPlay,
                inPlay.isEmpty(),
                seasons);
    }

    private static GroupDetail.TrackedSeason trackedSeason(GroupLeagueRow row, SeasonFacts facts) {
        return new GroupDetail.TrackedSeason(row.leagueApiId(), row.seasonYear(),
                facts == null ? String.valueOf(row.seasonYear()) : facts.label(),
                status(row, facts));
    }

    private static GroupDetail.SeasonStatus status(GroupLeagueRow row, SeasonFacts facts) {
        if (!row.active() || (facts != null && facts.phase() == Phase.FINISHED)) {
            return GroupDetail.SeasonStatus.FINISHED;
        }
        return facts != null && facts.phase() == Phase.IN_PLAY
                ? GroupDetail.SeasonStatus.IN_PLAY
                : GroupDetail.SeasonStatus.UPCOMING;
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
