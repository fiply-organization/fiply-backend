package com.fiply.groups.internal;

import com.fiply.groups.internal.domain.Group;
import com.fiply.groups.internal.domain.GroupLeague;
import com.fiply.groups.internal.domain.GroupLeagueRepository;
import com.fiply.groups.internal.domain.GroupMember;
import com.fiply.groups.internal.domain.GroupMemberRepository;
import com.fiply.groups.internal.domain.GroupRepository;
import com.fiply.groups.internal.domain.GroupSeasonMemberRepository;
import com.fiply.groups.internal.domain.InviteCode;
import com.fiply.groups.internal.domain.MemberInvitation;
import com.fiply.groups.internal.domain.MemberInvitationRepository;
import com.fiply.groups.internal.domain.MemberRole;
import com.fiply.groups.internal.port.CurrentUserPort;
import com.fiply.groups.internal.port.UserDirectoryPort;
import com.fiply.shared.CompetitionCalendar;
import com.fiply.shared.CompetitionCalendar.Phase;
import com.fiply.shared.CompetitionCalendar.SeasonFacts;
import com.fiply.shared.events.AdminActionEvent;
import com.fiply.shared.game.CompetitionSeason;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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
    private final GroupSeasonMemberRepository seasonMemberRepository;
    private final GroupSeasons groupSeasons;
    private final CurrentUserPort currentUserPort;
    private final UserDirectoryPort userDirectoryPort;
    private final CompetitionCalendar competitionCalendar;
    private final Clock clock;
    private final ApplicationEventPublisher eventPublisher;
    private final WrongInviteCodes wrongInviteCodes;
    private final MemberInvitationRepository invitationRepository;
    private final GroupInviteBudget inviteBudget;
    private final InvitationBlockGuard blockGuard;
    private final NoGroupPushes noGroupPushes;
    private final GroupEntries entries;
    private final GroupInviters inviters;

    @Transactional
    public UUID createGroup(String name, List<Long> leagueApiIds) {
        String trimmed = requireName(name);
        Set<Long> leagues = leagueApiIds == null ? Set.of() : new LinkedHashSet<>(leagueApiIds);
        requireCompetitionRoom(GroupLimits.COMPETITIONS, leagues.size(), 0);
        UUID userId = currentUserPort.currentUserId();
        requireNickname(userId);
        requireCreationRoom(userId);
        requireMembershipRoom(userId);
        OffsetDateTime now = OffsetDateTime.now(clock);

        Group group = groupRepository.save(Group.create(trimmed, userId, now));
        memberRepository.save(GroupMember.join(group, userId, MemberRole.OWNER, now));
        leagues.forEach(leagueApiId -> trackCurrentSeason(group, leagueApiId));
        return group.getId();
    }

    @Transactional
    public void update(UUID groupId, String name, List<Long> leagueApiIds) {
        Group group = ownedGroup(groupId);
        group.rename(requireName(name));
        retrackLeagues(group, leagueApiIds, true);
    }

    @Transactional
    public void adminUpdate(UUID groupId, String name, List<Long> leagueApiIds) {
        Group group = anyGroup(groupId);
        group.rename(requireName(name));
        retrackLeagues(group, leagueApiIds, false);
        audit("UPDATE_GROUP", groupId, leagueApiIds == null ? "name" : "name, competitions " + leagueApiIds);
    }

    @Transactional
    public void adminDelete(UUID groupId) {
        discard(anyGroup(groupId));
        audit("DELETE_GROUP", groupId, null);
    }

    @Transactional
    public void adminAddMember(UUID groupId, UUID userId) {
        Group group = anyGroup(groupId);
        if (memberRepository.findByGroupAndUserId(group, userId).isPresent()) {
            return;
        }
        if (!userDirectoryPort.profiles(List.of(userId)).containsKey(userId)) {
            throw new InvalidGroupException("Player " + userId + " does not exist");
        }
        requireNickname(userId);
        groupSeasons.activeSeasonsAfterFreezing(group);
        memberRepository.save(GroupMember.join(group, userId, MemberRole.MEMBER, OffsetDateTime.now(clock)));
        entries.record(GroupEntries.Kind.INVITATION_WITHDRAWN, invitationRepository.deleteReceived(group.getId(), userId));
        announceJoin(group, userId);
        audit("ADD_MEMBER", groupId, "player " + userId);
    }

    @Transactional
    public void adminRemoveMember(UUID groupId, UUID memberId) {
        Group group = anyGroup(groupId);
        GroupMember member = memberRepository.findByGroupAndUserId(group, memberId)
                .orElseThrow(() -> new InvalidGroupException("Player " + memberId + " is not in this group"));
        groupSeasons.activeSeasonsAfterFreezing(group);
        audit("REMOVE_MEMBER", groupId, "player " + memberId);
        if (memberRepository.countByGroup(group) == 1) {
            discard(group);
            return;
        }
        if (member.isOwner()) {
            passOnOrDiscard(member);
        } else {
            memberRepository.delete(member);
        }
        entries.record(GroupEntries.Kind.INVITATION_WITHDRAWN, invitationRepository.deleteSentFrom(groupId, memberId));
        group.rotateInviteCode();
    }

    @Transactional
    public void adminSetLimits(UUID groupId, Integer memberLimit, Integer competitionLimit) {
        anyGroup(groupId).changeLimits(memberLimit, competitionLimit);
        audit("SET_LIMITS", groupId, "members " + (memberLimit == null ? "standard" : memberLimit)
                + ", competitions " + (competitionLimit == null ? "standard" : competitionLimit));
    }

    @Transactional
    public void adminHandOver(UUID groupId, UUID newOwnerId) {
        Group group = anyGroup(groupId);
        GroupMember successor = memberRepository.findByGroupAndUserId(group, newOwnerId)
                .orElseThrow(() -> new InvalidGroupException("Player " + newOwnerId + " is not in this group"));
        if (successor.isOwner()) {
            return;
        }
        memberRepository.findByGroup(group).stream()
                .filter(GroupMember::isOwner)
                .forEach(owner -> owner.changeRole(MemberRole.MEMBER));
        memberRepository.flush();
        successor.changeRole(MemberRole.OWNER);
        audit("CHANGE_OWNER", groupId, "player " + newOwnerId);
    }

    @Transactional
    public String adminRotateInviteCode(UUID groupId) {
        String code = anyGroup(groupId).rotateInviteCode();
        audit("ROTATE_INVITE_CODE", groupId, null);
        return code;
    }

    private void audit(String action, UUID groupId, String detail) {
        currentUserPort.signedInUserId().ifPresent(adminId -> eventPublisher.publishEvent(
                AdminActionEvent.of(adminId, action, "GROUP", groupId, detail, OffsetDateTime.now(clock))));
    }

    @Transactional
    public JoinOutcome joinByCode(String code) {
        UUID userId = currentUserPort.currentUserId();
        wrongInviteCodes.requireNotLocked(userId);
        Optional<Group> found = groupRepository.lockByInviteCode(InviteCode.normalize(code));
        if (found.isEmpty()) {
            wrongInviteCodes.recordWrong(userId);
            throw new InvalidInviteCodeException(code);
        }
        wrongInviteCodes.clear(userId);
        Group group = found.get();
        if (memberRepository.findByGroupAndUserId(group, userId).isPresent()) {
            return new JoinOutcome(group.getId(), true);
        }
        requireRoomFor(group);
        requireNickname(userId);
        requireMembershipRoom(userId);
        groupSeasons.activeSeasonsAfterFreezing(group);
        memberRepository.save(GroupMember.join(group, userId, MemberRole.MEMBER, OffsetDateTime.now(clock)));
        boolean invited = invitationRepository.deleteReceived(group.getId(), userId) > 0;
        entries.record(invited ? GroupEntries.Kind.INVITATION_ACCEPTED : GroupEntries.Kind.JOINED_BY_CODE);
        announceJoin(group, userId);
        return new JoinOutcome(group.getId(), false);
    }

    @Transactional
    public void invite(UUID groupId, UUID inviteeId) {
        UUID me = currentUserPort.currentUserId();
        Group group = anyGroup(groupId);
        if (memberRepository.findByGroupAndUserId(group, me).isEmpty()) {
            throw new GroupNotFoundException(groupId);
        }
        requireNickname(me);
        if (memberRepository.findByGroupAndUserId(group, inviteeId).isPresent()) {
            throw new InvitationConflictException(InvitationConflictException.Reason.ALREADY_MEMBER,
                    "Player " + inviteeId + " is already in this group");
        }
        if (!userDirectoryPort.hasChosenNickname(inviteeId)) {
            throw new UnknownPlayerException(inviteeId);
        }
        blockGuard.requireNotBlocked(me, inviteeId);
        if (invitationRepository.findByGroupAndInviteeId(group, inviteeId).isPresent()) {
            throw new InvitationConflictException(InvitationConflictException.Reason.ALREADY_INVITED,
                    "Player " + inviteeId + " already has an invitation to this group");
        }
        requireRoomFor(group);
        if (memberRepository.countByUserId(inviteeId) >= GroupLimits.JOINED_GROUPS) {
            throw new GroupLimitException(GroupLimitException.Reason.INVITEE_GROUP_LIMIT_REACHED,
                    GroupLimits.JOINED_GROUPS, "Player " + inviteeId + " is already in as many groups as a player "
                    + "may be");
        }
        inviteBudget.spendOne(me);
        invitationRepository.save(MemberInvitation.of(group, inviteeId, me, OffsetDateTime.now(clock)));
        entries.record(GroupEntries.Kind.INVITATION_SENT);
        inviters.remember(me);
        eventPublisher.publishEvent(new MemberInvited(group.getId(), group.getName(), inviteeId, me));
    }

    @Transactional
    public void cancelInvitation(UUID groupId, UUID inviteeId) {
        UUID me = currentUserPort.currentUserId();
        int withdrawn = invitationRepository.deleteSent(groupId, inviteeId, me);
        entries.record(GroupEntries.Kind.INVITATION_WITHDRAWN, withdrawn);
        if (withdrawn == 0
                && groupRepository.isMember(groupId, inviteeId)) {
            throw new InvitationConflictException(InvitationConflictException.Reason.ALREADY_MEMBER,
                    "Player " + inviteeId + " has already accepted the invitation");
        }
    }

    @Transactional
    public int dropInvitationsBetween(UUID one, UUID other) {
        int dropped = invitationRepository.deleteBetween(one, other);
        entries.record(GroupEntries.Kind.INVITATION_WITHDRAWN, dropped);
        return dropped;
    }

    @Transactional
    public JoinOutcome acceptInvitation(UUID groupId) {
        UUID me = currentUserPort.currentUserId();
        Group group = groupRepository.lockById(groupId).orElseThrow(() -> new InvitationNotFoundException(groupId));
        MemberInvitation invitation = invitationRepository.findByGroupAndInviteeId(group, me)
                .orElseThrow(() -> new InvitationNotFoundException(groupId));
        requireRoomFor(group);
        requireNickname(me);
        requireMembershipRoom(me);
        groupSeasons.activeSeasonsAfterFreezing(group);
        invitationRepository.delete(invitation);
        entries.record(GroupEntries.Kind.INVITATION_ACCEPTED);
        memberRepository.save(GroupMember.join(group, me, MemberRole.MEMBER, OffsetDateTime.now(clock)));
        announceJoin(group, me);
        return new JoinOutcome(group.getId(), false);
    }

    @Transactional
    public void declineInvitation(UUID groupId) {
        entries.record(GroupEntries.Kind.INVITATION_DECLINED,
                invitationRepository.deleteReceived(groupId, currentUserPort.currentUserId()));
    }

    private void requireRoomFor(Group group) {
        int limit = GroupLimits.membersOf(group);
        if (memberRepository.countByGroup(group) >= limit) {
            throw new GroupLimitException(GroupLimitException.Reason.GROUP_FULL, limit,
                    "The group already has " + limit + " players");
        }
    }

    private void announceJoin(Group group, UUID userId) {
        memberRepository.findByGroup(group).stream()
                .filter(GroupMember::isOwner)
                .findFirst()
                .ifPresent(owner -> eventPublisher.publishEvent(
                        new MemberJoined(group.getId(), group.getName(), owner.getUserId(), userId)));
    }

    private void requireCreationRoom(UUID userId) {
        groupRepository.lockCreator(userId);
        if (groupRepository.countByCreatedBy(userId) >= GroupLimits.CREATED_GROUPS) {
            throw new GroupLimitException(GroupLimitException.Reason.GROUP_CREATION_LIMIT_REACHED,
                    GroupLimits.CREATED_GROUPS, "A player may create at most " + GroupLimits.CREATED_GROUPS + " group");
        }
    }

    private void requireMembershipRoom(UUID userId) {
        if (memberRepository.countByUserId(userId) >= GroupLimits.JOINED_GROUPS) {
            throw new GroupLimitException(GroupLimitException.Reason.GROUP_LIMIT_REACHED, GroupLimits.JOINED_GROUPS,
                    "A player may be in at most " + GroupLimits.JOINED_GROUPS + " groups");
        }
    }

    private void requireNickname(UUID userId) {
        if (!userDirectoryPort.hasChosenNickname(userId)) {
            throw new NicknameRequiredException(userId);
        }
    }

    @Transactional
    public String rotateInviteCode(UUID groupId) {
        return ownedGroup(groupId).rotateInviteCode();
    }

    @Transactional
    public void leave(UUID groupId) {
        Group group = anyGroup(groupId);
        UUID userId = currentUserPort.currentUserId();
        GroupMember member = memberRepository.findByGroupAndUserId(group, userId)
                .orElseThrow(() -> new GroupNotFoundException(groupId));
        if (!member.isOwner()) {
            groupSeasons.activeSeasonsAfterFreezing(group);
            memberRepository.delete(member);
            entries.record(GroupEntries.Kind.INVITATION_WITHDRAWN, invitationRepository.deleteSentFrom(groupId, userId));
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
        List<GroupLeague> active = groupSeasons.activeSeasonsAfterFreezing(group);
        if (!inPlay(active).isEmpty()) {
            throw new GroupLockedException(GroupLockedException.Reason.MEMBER_REMOVAL_LOCKED,
                    "Nobody can be removed while a competition the group tracks is being played");
        }
        GroupMember member = memberRepository.findByGroupAndUserId(group, memberId)
                .orElseThrow(() -> new InvalidGroupException("Player " + memberId + " is not in this group"));
        memberRepository.delete(member);
        entries.record(GroupEntries.Kind.INVITATION_WITHDRAWN, invitationRepository.deleteSentFrom(groupId, memberId));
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
        groupRepository.lockGroupsOfMember(userId);
        seasonMemberRepository.deleteByUserId(userId);
        invitationRepository.deleteAllOf(userId);
        memberRepository.findByUserId(userId).forEach(member -> {
            if (member.isOwner()) {
                passOnOrDiscard(member);
            } else {
                memberRepository.delete(member);
            }
        });
        groupRepository.forgetCreator(userId);
        noGroupPushes.forget(userId);
        inviters.forget(userId);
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
        seasonMemberRepository.deleteByGroup(group);
        leagueRepository.deleteByGroup(group);
        memberRepository.deleteByGroup(group);
        leagueRepository.flush();
        memberRepository.flush();
        groupRepository.delete(group);
    }

    private Group anyGroup(UUID groupId) {
        return groupRepository.lockById(groupId).orElseThrow(() -> new GroupNotFoundException(groupId));
    }

    private Group ownedGroup(UUID groupId) {
        Group group = anyGroup(groupId);
        GroupMember member = memberRepository.findByGroupAndUserId(group, currentUserPort.currentUserId())
                .orElseThrow(() -> new GroupNotFoundException(groupId));
        if (!member.isOwner()) {
            throw new NotGroupOwnerException(groupId);
        }
        return group;
    }

    private Set<Long> inPlay(List<GroupLeague> active) {
        Map<CompetitionSeason, SeasonFacts> facts = groupSeasons.facts(active);
        return active.stream()
                .filter(season -> {
                    SeasonFacts seasonFacts = facts.get(season.season());
                    return seasonFacts != null && seasonFacts.phase() == Phase.IN_PLAY;
                })
                .map(GroupLeague::getLeagueApiId)
                .collect(Collectors.toSet());
    }

    private void retrackLeagues(Group group, List<Long> leagueApiIds, boolean guarded) {
        if (leagueApiIds == null) {
            return;
        }
        Set<Long> wanted = new LinkedHashSet<>(leagueApiIds);
        List<GroupLeague> active = groupSeasons.activeSeasonsAfterFreezing(group);
        if (guarded) {
            requireCompetitionRoom(GroupLimits.competitionsOf(group), wanted.size(), active.size());
        }
        List<GroupLeague> dropped = active.stream()
                .filter(season -> !wanted.contains(season.getLeagueApiId()))
                .toList();
        Set<Long> droppedInPlay = guarded ? inPlay(dropped) : Set.of();
        if (!droppedInPlay.isEmpty()) {
            throw new GroupLockedException(GroupLockedException.Reason.COMPETITION_IN_PLAY,
                    "Competitions " + droppedInPlay + " are being played and cannot leave the group until they end");
        }
        if (!dropped.isEmpty()) {
            leagueRepository.deleteAll(dropped);
            leagueRepository.flush();
        }
        Set<Long> kept = active.stream()
                .map(GroupLeague::getLeagueApiId)
                .filter(wanted::contains)
                .collect(Collectors.toSet());
        wanted.stream()
                .filter(leagueApiId -> !kept.contains(leagueApiId))
                .forEach(leagueApiId -> trackCurrentSeason(group, leagueApiId));
    }

    private static void requireCompetitionRoom(int limit, int wanted, int tracked) {
        if (wanted > limit && wanted > tracked) {
            throw new GroupLimitException(GroupLimitException.Reason.COMPETITION_LIMIT_REACHED, limit,
                    "This group plays at most " + limit + " competitions at a time");
        }
    }

    private void trackCurrentSeason(Group group, long leagueApiId) {
        CompetitionSeason season = competitionCalendar.currentSeason(leagueApiId)
                .orElseThrow(() -> new InvalidGroupException("Competition " + leagueApiId + " has no current season"));
        if (leagueRepository.findByGroupAndLeagueApiIdAndSeasonYear(group, leagueApiId, season.seasonYear())
                .isPresent()) {
            throw new GroupLockedException(GroupLockedException.Reason.SEASON_FINISHED,
                    "The group already played the " + season.seasonYear() + " season of competition " + leagueApiId
                            + " to the end; its next season is not out yet");
        }
        leagueRepository.save(GroupLeague.track(group, season, OffsetDateTime.now(clock)));
    }

    private static String requireName(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidGroupException("Group name is required");
        }
        return trimmed;
    }
}
