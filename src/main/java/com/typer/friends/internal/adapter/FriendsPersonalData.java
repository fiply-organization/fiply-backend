package com.typer.friends.internal.adapter;

import com.typer.friends.internal.domain.Friendship;
import com.typer.friends.internal.domain.FriendshipRepository;
import com.typer.shared.PersonalDataContributor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

@Component
@RequiredArgsConstructor
class FriendsPersonalData implements PersonalDataContributor {

    private final FriendshipRepository friendshipRepository;

    @Override
    @Transactional(readOnly = true)
    public PersonalDataSection exportFor(UUID userId) {
        List<Relation> relations = Stream.of(
                        friendshipRepository.findFriendshipsOf(userId).stream()
                                .map(friendship -> relation(userId, friendship, "FRIENDS")),
                        friendshipRepository.findInvitationsFrom(userId).stream()
                                .map(friendship -> relation(userId, friendship, "INVITED_BY_ME")),
                        friendshipRepository.findInvitationsTo(userId).stream()
                                .map(friendship -> relation(userId, friendship, "INVITED_ME")))
                .flatMap(stream -> stream)
                .toList();
        return new PersonalDataSection("friends", relations);
    }

    private static Relation relation(UUID userId, Friendship friendship, String state) {
        return new Relation(friendship.otherThan(userId), state, friendship.getCreatedAt(),
                friendship.getAcceptedAt());
    }

    private record Relation(UUID userId, String state, OffsetDateTime invitedAt, OffsetDateTime acceptedAt) {
    }
}
