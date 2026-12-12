package com.fiply.friends.internal;

import com.fiply.friends.internal.domain.FriendCode;
import com.fiply.friends.internal.domain.FriendLink;
import com.fiply.friends.internal.domain.FriendLinkRepository;
import com.fiply.friends.internal.domain.Friendship;
import com.fiply.friends.internal.domain.FriendshipRepository;
import com.fiply.friends.internal.port.BlockListPort;
import com.fiply.friends.internal.port.CurrentUserPort;
import com.fiply.friends.internal.port.UserDirectoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class FriendService {

    private final FriendshipRepository friendshipRepository;
    private final FriendLinkRepository linkRepository;
    private final CurrentUserPort currentUserPort;
    private final UserDirectoryPort userDirectory;
    private final ApplicationEventPublisher eventPublisher;
    private final FriendInviteBudget inviteBudget;
    private final BlockListPort blockList;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<FriendshipView> friends() {
        UUID me = currentUserPort.currentUserId();
        return views(me, friendshipRepository.findFriendshipsOf(me));
    }

    @Transactional(readOnly = true)
    public List<FriendshipView> friendsOf(UUID userId) {
        return views(userId, friendshipRepository.findFriendshipsOf(userId));
    }

    @Transactional(readOnly = true)
    public FriendInvitations invitations() {
        UUID me = currentUserPort.currentUserId();
        return new FriendInvitations(
                views(me, friendshipRepository.findInvitationsTo(me)),
                views(me, friendshipRepository.findInvitationsFrom(me)));
    }

    @Transactional(readOnly = true)
    public FriendshipView relation(UUID otherId) {
        UUID me = currentUserPort.currentUserId();
        requireSomebodyElse(me, otherId);
        requireActive(otherId);
        return view(me, otherId, friendshipRepository.findBetween(me, otherId));
    }

    @Transactional
    public FriendshipView befriend(UUID otherId) {
        UUID me = currentUserPort.currentUserId();
        requireSomebodyElse(me, otherId);
        requireActive(otherId);
        requireNotBlocked(me, otherId, () -> new UnknownPlayerException(otherId));
        requireNickname(me);
        OffsetDateTime now = OffsetDateTime.now(clock);
        Optional<Friendship> existing = friendshipRepository.findBetween(me, otherId);
        if (existing.isEmpty()) {
            inviteBudget.spendOne(me);
            Friendship invitation = friendshipRepository.save(Friendship.invitation(me, otherId, now));
            eventPublisher.publishEvent(new FriendshipNotice(otherId, me, FriendshipNotice.Kind.INVITED));
            return view(me, otherId, Optional.of(invitation));
        }
        Friendship friendship = existing.get();
        if (!friendship.isAccepted() && friendship.getInviteeId().equals(me)) {
            friendship.accept(now);
            eventPublisher.publishEvent(new FriendshipNotice(otherId, me, FriendshipNotice.Kind.ACCEPTED));
        }
        return view(me, otherId, existing);
    }

    @Transactional
    public FriendshipView inviteByLogin(String login) {
        UUID me = currentUserPort.currentUserId();
        requireNickname(me);
        UUID otherId = userDirectory.findPlayerByLogin(login).orElseThrow(UnknownLoginException::new);
        requireSomebodyElse(me, otherId);
        requireNotBlocked(me, otherId, UnknownLoginException::new);
        Optional<Friendship> existing = friendshipRepository.findBetween(me, otherId);
        if (existing.isPresent() && existing.get().isAccepted()) {
            throw new AlreadyFriendsException(otherId);
        }
        if (existing.isPresent() && existing.get().getInviterId().equals(me)) {
            throw new AlreadyInvitedException(otherId);
        }
        return befriend(otherId);
    }

    @Transactional
    public void unfriend(UUID otherId) {
        UUID me = currentUserPort.currentUserId();
        friendshipRepository.findBetween(me, otherId).ifPresent(friendshipRepository::delete);
    }

    @Transactional
    public void dropInvitation(UUID otherId) {
        UUID me = currentUserPort.currentUserId();
        if (friendshipRepository.deleteInvitationBetween(me, otherId) == 0
                && friendshipRepository.findBetween(me, otherId).filter(Friendship::isAccepted).isPresent()) {
            throw new AlreadyFriendsException(otherId);
        }
    }

    @Transactional
    public FriendLinkView myLink() {
        UUID me = currentUserPort.currentUserId();
        requireNickname(me);
        FriendLink link = linkRepository.findById(me)
                .orElseGet(() -> linkRepository.save(FriendLink.issue(me, OffsetDateTime.now(clock))));
        return new FriendLinkView(link.getCode());
    }

    @Transactional
    public FriendLinkView rotateLink() {
        UUID me = currentUserPort.currentUserId();
        requireNickname(me);
        OffsetDateTime now = OffsetDateTime.now(clock);
        return new FriendLinkView(linkRepository.findById(me)
                .map(link -> link.rotate(now))
                .orElseGet(() -> linkRepository.save(FriendLink.issue(me, now)).getCode()));
    }

    @Transactional(readOnly = true)
    public FriendshipView linkOwner(String code) {
        UUID me = currentUserPort.currentUserId();
        UUID owner = ownerOfLink(me, code);
        return view(me, owner, friendshipRepository.findBetween(me, owner));
    }

    @Transactional
    public FriendshipView befriendByLink(String code) {
        UUID me = currentUserPort.currentUserId();
        UUID owner = ownerOfLink(me, code);
        requireNickname(me);
        OffsetDateTime now = OffsetDateTime.now(clock);
        Optional<Friendship> existing = friendshipRepository.findBetween(me, owner);
        if (existing.isEmpty()) {
            Friendship friendship = friendshipRepository.save(Friendship.accepted(owner, me, now));
            eventPublisher.publishEvent(new FriendshipNotice(owner, me, FriendshipNotice.Kind.ACCEPTED));
            return view(me, owner, Optional.of(friendship));
        }
        if (!existing.get().isAccepted()) {
            existing.get().accept(now);
            eventPublisher.publishEvent(new FriendshipNotice(owner, me, FriendshipNotice.Kind.ACCEPTED));
        }
        return view(me, owner, existing);
    }

    private UUID ownerOfLink(UUID me, String code) {
        FriendLink link = linkRepository.findByCode(FriendCode.normalize(code))
                .orElseThrow(FriendLinkNotFoundException::new);
        UUID owner = link.getUserId();
        if (owner.equals(me)) {
            throw new InvalidFriendRequestException("That is your own link");
        }
        if (!userDirectory.isActive(owner) || !userDirectory.hasChosenNickname(owner)) {
            throw new FriendLinkNotFoundException();
        }
        requireNotBlocked(me, owner, FriendLinkNotFoundException::new);
        return owner;
    }

    private void requireNotBlocked(UUID me, UUID otherId, Supplier<RuntimeException> unknownToTheBlocked) {
        if (!blockList.blockedEitherWay(me, otherId)) {
            return;
        }
        if (blockList.hasBlocked(me, otherId)) {
            throw new PlayerBlockedException(otherId);
        }
        throw unknownToTheBlocked.get();
    }

    private void requireNickname(UUID userId) {
        if (!userDirectory.hasChosenNickname(userId)) {
            throw new NicknameRequiredException(userId);
        }
    }

    @Transactional
    public int separate(UUID one, UUID other) {
        return friendshipRepository.deleteBetween(one, other);
    }

    @Transactional
    public void forget(UUID userId) {
        friendshipRepository.deleteAllOf(userId);
        linkRepository.deleteById(userId);
    }

    private void requireSomebodyElse(UUID me, UUID otherId) {
        if (me.equals(otherId)) {
            throw new InvalidFriendRequestException("A player cannot be their own friend");
        }
    }

    private void requireActive(UUID userId) {
        if (!userDirectory.isActive(userId)) {
            throw new UnknownPlayerException(userId);
        }
    }

    private List<FriendshipView> views(UUID me, List<Friendship> friendships) {
        Map<UUID, UserDirectoryPort.PlayerProfile> profiles = userDirectory.profiles(
                friendships.stream().map(friendship -> friendship.otherThan(me)).toList());
        return friendships.stream()
                .map(friendship -> toView(me, friendship, profiles.get(friendship.otherThan(me))))
                .toList();
    }

    private FriendshipView view(UUID me, UUID otherId, Optional<Friendship> friendship) {
        UserDirectoryPort.PlayerProfile profile = userDirectory.profiles(List.of(otherId)).get(otherId);
        return friendship.map(found -> toView(me, found, profile))
                .orElseGet(() -> toView(otherId, profile, FriendshipState.NONE, null));
    }

    private static FriendshipView toView(UUID me, Friendship friendship, UserDirectoryPort.PlayerProfile profile) {
        UUID otherId = friendship.otherThan(me);
        if (friendship.isAccepted()) {
            return toView(otherId, profile, FriendshipState.FRIENDS, friendship.getAcceptedAt());
        }
        FriendshipState state = friendship.getInviterId().equals(me)
                ? FriendshipState.INVITED_BY_ME
                : FriendshipState.INVITED_ME;
        return toView(otherId, profile, state, friendship.getCreatedAt());
    }

    private static FriendshipView toView(UUID otherId, UserDirectoryPort.PlayerProfile profile, FriendshipState state,
                                         OffsetDateTime since) {
        return new FriendshipView(otherId, profile == null ? null : profile.login(),
                profile == null ? null : profile.avatar(), state, since);
    }
}
