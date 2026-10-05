package com.typer.friends.internal;

import com.typer.friends.internal.domain.FriendCode;
import com.typer.friends.internal.domain.FriendLink;
import com.typer.friends.internal.domain.FriendLinkRepository;
import com.typer.friends.internal.domain.Friendship;
import com.typer.friends.internal.domain.FriendshipRepository;
import com.typer.friends.internal.port.CurrentUserPort;
import com.typer.friends.internal.port.UserDirectoryPort;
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

@Service
@RequiredArgsConstructor
public class FriendService {

    private final FriendshipRepository friendshipRepository;
    private final FriendLinkRepository linkRepository;
    private final CurrentUserPort currentUserPort;
    private final UserDirectoryPort userDirectory;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<FriendshipView> friends() {
        UUID me = currentUserPort.currentUserId();
        return views(me, friendshipRepository.findFriendshipsOf(me));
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
        requireNickname(me);
        OffsetDateTime now = OffsetDateTime.now(clock);
        Optional<Friendship> existing = friendshipRepository.findBetween(me, otherId);
        if (existing.isEmpty()) {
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
    public void unfriend(UUID otherId) {
        UUID me = currentUserPort.currentUserId();
        friendshipRepository.findBetween(me, otherId).ifPresent(friendshipRepository::delete);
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
        Optional<FriendLink> existing = linkRepository.findById(me);
        if (existing.isEmpty()) {
            return new FriendLinkView(linkRepository.save(FriendLink.issue(me, now)).getCode());
        }
        return new FriendLinkView(existing.get().rotate(now));
    }

    @Transactional
    public FriendshipView befriendByLink(String code) {
        UUID me = currentUserPort.currentUserId();
        FriendLink link = linkRepository.findByCode(FriendCode.normalize(code))
                .orElseThrow(FriendLinkNotFoundException::new);
        UUID owner = link.getUserId();
        if (owner.equals(me)) {
            throw new InvalidFriendRequestException("That is your own link");
        }
        requireActive(owner);
        if (!userDirectory.hasChosenNickname(owner)) {
            throw new FriendLinkNotFoundException();
        }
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

    private void requireNickname(UUID userId) {
        if (!userDirectory.hasChosenNickname(userId)) {
            throw new NicknameRequiredException(userId);
        }
    }

    @Transactional
    public void forget(UUID userId) {
        friendshipRepository.deleteAllOf(userId);
        linkRepository.findById(userId).ifPresent(linkRepository::delete);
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
        if (friendship.isEmpty()) {
            return new FriendshipView(otherId, loginOf(profile), avatarOf(profile), FriendshipState.NONE, null);
        }
        return toView(me, friendship.get(), profile);
    }

    private static FriendshipView toView(UUID me, Friendship friendship, UserDirectoryPort.PlayerProfile profile) {
        UUID otherId = friendship.otherThan(me);
        if (friendship.isAccepted()) {
            return new FriendshipView(otherId, loginOf(profile), avatarOf(profile), FriendshipState.FRIENDS,
                    friendship.getAcceptedAt());
        }
        FriendshipState state = friendship.getInviterId().equals(me)
                ? FriendshipState.INVITED_BY_ME
                : FriendshipState.INVITED_ME;
        return new FriendshipView(otherId, loginOf(profile), avatarOf(profile), state, friendship.getCreatedAt());
    }

    private static String loginOf(UserDirectoryPort.PlayerProfile profile) {
        return profile == null ? null : profile.login();
    }

    private static String avatarOf(UserDirectoryPort.PlayerProfile profile) {
        return profile == null ? null : profile.avatarUrl();
    }
}
