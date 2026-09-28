package com.typer.friends.internal;

import com.typer.friends.FriendsApi;
import com.typer.friends.internal.domain.FriendshipRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
class FriendsApiImpl implements FriendsApi {

    private final FriendshipRepository friendshipRepository;

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> friendsOf(UUID userId) {
        return friendshipRepository.findFriendshipsOf(userId).stream()
                .map(friendship -> friendship.otherThan(userId))
                .collect(Collectors.toUnmodifiableSet());
    }
}
