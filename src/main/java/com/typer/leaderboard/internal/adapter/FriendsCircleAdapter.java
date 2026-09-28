package com.typer.leaderboard.internal.adapter;

import com.typer.friends.FriendsApi;
import com.typer.leaderboard.internal.port.FriendsPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class FriendsCircleAdapter implements FriendsPort {

    private final FriendsApi friendsApi;

    @Override
    public Set<UUID> friendsOf(UUID userId) {
        return friendsApi.friendsOf(userId);
    }
}
