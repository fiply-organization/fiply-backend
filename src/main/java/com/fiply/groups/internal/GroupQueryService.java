package com.fiply.groups.internal;

import com.fiply.groups.GroupMemberPreview;
import com.fiply.groups.internal.domain.Group;
import com.fiply.groups.internal.domain.GroupLeagueRow;
import com.fiply.groups.internal.domain.GroupMember;
import com.fiply.groups.internal.domain.GroupMemberRepository;
import com.fiply.groups.internal.domain.GroupRepository;
import com.fiply.groups.internal.domain.GroupMemberRow;
import com.fiply.groups.internal.domain.InviteCode;
import com.fiply.groups.internal.domain.MemberInvitation;
import com.fiply.groups.internal.domain.MemberInvitationRepository;
import com.fiply.groups.internal.port.CurrentUserPort;
import com.fiply.groups.internal.port.UserDirectoryPort;
import com.fiply.shared.CompetitionCalendar;
import com.fiply.shared.CompetitionCalendar.Phase;
import com.fiply.shared.CompetitionCalendar.SeasonFacts;
import com.fiply.shared.game.CompetitionSeason;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class GroupQueryService {

    private static final int PREVIEW_SIZE = 3;

    private final GroupRepository groupRepository;
    private final GroupMemberRepository memberRepository;
    private final UserDirectoryPort userDirectoryPort;
    private final CurrentUserPort currentUserPort;
    private final CompetitionCalendar competitionCalendar;
    private final WrongInviteCodes wrongInviteCodes;
    private final GroupInviters inviters;
    private final MemberInvitationRepository invitationRepository;
    private final InvitationBlockGuard blockGuard;

    @Transactional(readOnly = true)
    public GroupDetail detail(UUID groupId) {
        Group group = groupRepository.findById(groupId).orElseThrow(() -> new GroupNotFoundException(groupId));
        GroupMember me = memberRepository.findByGroupAndUserId(group, currentUserPort.currentUserId())
                .orElseThrow(() -> new GroupNotFoundException(groupId));

        List<GroupDetail.TrackedSeason> seasons = seasonsOf(groupId);
        List<Long> inPlay = inPlay(seasons);
        return new GroupDetail(
                group.getId(),
                group.getName(),
                activeLeagues(seasons),
                me.isOwner(),
                group.getInviteCode(),
                me.getShareToken(),
                membersOf(group),
                inPlay,
                inPlay.isEmpty(),
                seasons,
                GroupLimits.membersOf(group),
                GroupLimits.competitionsOf(group));
    }

    @Transactional(readOnly = true)
    public GroupLimitsView limits() {
        long created = groupRepository.countByCreatedBy(currentUserPort.currentUserId());
        return new GroupLimitsView(GroupLimits.MEMBERS, GroupLimits.COMPETITIONS, GroupLimits.CREATED_GROUPS,
                created, created < GroupLimits.CREATED_GROUPS, GroupLimits.WRONG_CODES_IN_A_ROW,
                GroupLimits.WRONG_CODE_LOCK.toSeconds(), GroupLimits.JOINED_GROUPS);
    }

    @Transactional(readOnly = true)
    public AdminGroupView adminDetail(UUID groupId) {
        Group group = groupRepository.findById(groupId).orElseThrow(() -> new GroupNotFoundException(groupId));
        List<GroupDetail.TrackedSeason> seasons = seasonsOf(groupId);
        return new AdminGroupView(group.getId(), group.getName(), group.getInviteCode(), group.getCreatedAt(),
                membersOf(group), activeLeagues(seasons), inPlay(seasons), seasons,
                GroupLimits.membersOf(group), GroupLimits.competitionsOf(group),
                group.getMemberLimit(), group.getCompetitionLimit());
    }

    private List<GroupDetail.Member> membersOf(Group group) {
        List<GroupMember> members = memberRepository.findByGroup(group);
        Map<UUID, UserDirectoryPort.PlayerProfile> profiles = userDirectoryPort.profiles(
                members.stream().map(GroupMember::getUserId).toList());
        return members.stream()
                .map(member -> toMember(member, profiles.get(member.getUserId())))
                .sorted(Comparator.comparing(GroupDetail.Member::role)
                        .thenComparing(GroupDetail.Member::joinedAt))
                .toList();
    }

    private static List<Long> inPlay(List<GroupDetail.TrackedSeason> seasons) {
        return seasons.stream()
                .filter(season -> season.status() == GroupDetail.SeasonStatus.IN_PLAY)
                .map(GroupDetail.TrackedSeason::leagueApiId)
                .sorted()
                .toList();
    }

    @Transactional
    public GroupInvitation invitation(String code, String from) {
        UUID userId = currentUserPort.currentUserId();
        wrongInviteCodes.requireNotLocked(userId);
        Optional<Group> found = groupRepository.findByInviteCode(InviteCode.normalize(code));
        if (found.isEmpty()) {
            wrongInviteCodes.recordWrong(userId);
            throw new InvalidInviteCodeException(code);
        }
        wrongInviteCodes.clear(userId);
        Group group = found.get();
        boolean alreadyMember = memberRepository.findByGroupAndUserId(group, userId).isPresent();
        List<UUID> preview = memberRepository.findByGroupOrderByJoinedAtAscIdAsc(group).stream()
                .limit(PREVIEW_SIZE)
                .map(GroupMember::getUserId)
                .toList();
        UUID inviter = from == null || from.isBlank() ? null : memberRepository.findByGroupAndShareToken(group, from)
                .map(GroupMember::getUserId)
                .orElse(null);
        if (inviter != null && !inviter.equals(userId)) {
            inviters.remember(inviter);
        }
        Map<UUID, UserDirectoryPort.PlayerProfile> profiles = userDirectoryPort.profiles(
                inviter == null ? preview : Stream.concat(preview.stream(), Stream.of(inviter)).distinct().toList());
        long memberCount = memberRepository.countByGroup(group);
        int memberLimit = GroupLimits.membersOf(group);
        return new GroupInvitation(group.getId(), group.getName(), memberCount, memberLimit,
                preview.stream().map(member -> memberPreview(member, profiles)).toList(),
                inviter == null ? null : memberPreview(inviter, profiles),
                activeLeagues(seasonsOf(group.getId())), alreadyMember,
                !alreadyMember && memberCount >= memberLimit);
    }

    @Transactional(readOnly = true)
    public List<GroupInviteOption> inviteOptions(UUID userId) {
        if (!userDirectoryPort.hasChosenNickname(userId)) {
            throw new UnknownPlayerException(userId);
        }
        UUID me = currentUserPort.currentUserId();
        blockGuard.requireNotBlocked(me, userId);
        List<Group> mine = groupRepository.findGroupsByMember(me);
        if (mine.isEmpty()) {
            return List.of();
        }
        List<UUID> groupIds = mine.stream().map(Group::getId).toList();
        Map<UUID, List<UUID>> members = membersByGroup(groupIds);
        Set<UUID> invited = invitationRepository.findInvitedGroupIds(userId, groupIds);
        return mine.stream()
                .map(group -> {
                    List<UUID> inGroup = members.getOrDefault(group.getId(), List.of());
                    GroupInviteOption.State state = inGroup.contains(userId) ? GroupInviteOption.State.MEMBER
                            : invited.contains(group.getId()) ? GroupInviteOption.State.INVITED
                            : GroupInviteOption.State.INVITABLE;
                    return new GroupInviteOption(group.getId(), group.getName(), inGroup.size(),
                            GroupLimits.membersOf(group), inGroup.size() >= GroupLimits.membersOf(group), state);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<WaitingGroupInvitation> waitingInvitations() {
        List<MemberInvitation> invitations = invitationRepository.findWaitingFor(currentUserPort.currentUserId());
        if (invitations.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<UUID>> members = membersByGroup(
                invitations.stream().map(invitation -> invitation.getGroup().getId()).toList());
        Map<UUID, UserDirectoryPort.PlayerProfile> profiles = userDirectoryPort.profiles(Stream.concat(
                        members.values().stream().flatMap(inGroup -> inGroup.stream().limit(PREVIEW_SIZE)),
                        invitations.stream().map(MemberInvitation::getInviterId))
                .distinct()
                .toList());
        return invitations.stream()
                .map(invitation -> {
                    Group group = invitation.getGroup();
                    List<UUID> inGroup = members.getOrDefault(group.getId(), List.of());
                    return new WaitingGroupInvitation(group.getId(), group.getName(), inGroup.size(),
                            GroupLimits.membersOf(group), inGroup.size() >= GroupLimits.membersOf(group),
                            inGroup.stream().limit(PREVIEW_SIZE).map(member -> memberPreview(member, profiles))
                                    .toList(),
                            memberPreview(invitation.getInviterId(), profiles),
                            activeLeagues(seasonsOf(group.getId())), invitation.getCreatedAt());
                })
                .toList();
    }

    private Map<UUID, List<UUID>> membersByGroup(List<UUID> groupIds) {
        return groupRepository.findMembersByGroupIds(groupIds).stream()
                .collect(Collectors.groupingBy(GroupMemberRow::groupId,
                        Collectors.mapping(GroupMemberRow::userId, Collectors.toList())));
    }

    private static GroupMemberPreview memberPreview(UUID userId, Map<UUID, UserDirectoryPort.PlayerProfile> profiles) {
        UserDirectoryPort.PlayerProfile profile = profiles.get(userId);
        return new GroupMemberPreview(userId, profile == null ? null : profile.login(),
                profile == null ? null : profile.avatar());
    }

    private List<GroupDetail.TrackedSeason> seasonsOf(UUID groupId) {
        List<GroupLeagueRow> tracked = groupRepository.findLeaguesByGroupIds(List.of(groupId));
        Map<CompetitionSeason, SeasonFacts> facts = competitionCalendar.facts(
                tracked.stream().map(GroupLeagueRow::season).toList());
        return tracked.stream()
                .map(row -> trackedSeason(row, facts.get(row.season())))
                .sorted(Comparator.comparing((GroupDetail.TrackedSeason season) ->
                                season.status() == GroupDetail.SeasonStatus.FINISHED)
                        .thenComparing(Comparator.comparingInt(GroupDetail.TrackedSeason::seasonYear).reversed())
                        .thenComparingLong(GroupDetail.TrackedSeason::leagueApiId))
                .toList();
    }

    private static List<Long> activeLeagues(List<GroupDetail.TrackedSeason> seasons) {
        return seasons.stream()
                .filter(season -> season.status() != GroupDetail.SeasonStatus.FINISHED)
                .map(GroupDetail.TrackedSeason::leagueApiId)
                .sorted()
                .toList();
    }

    private static GroupDetail.TrackedSeason trackedSeason(GroupLeagueRow row, SeasonFacts facts) {
        return new GroupDetail.TrackedSeason(row.leagueApiId(), row.seasonYear(),
                facts == null ? String.valueOf(row.seasonYear()) : facts.label(),
                row.countedFrom(), status(row, facts));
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
                profile == null ? null : profile.avatar(),
                member.getRole(),
                member.getJoinedAt());
    }
}
