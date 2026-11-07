package com.fiply.leaderboard.internal.adapter;

import com.fiply.leaderboard.internal.port.UserDirectoryPort;
import com.fiply.users.UserRef;
import com.fiply.users.UsersApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component("leaderboardUsersDirectoryAdapter")
@RequiredArgsConstructor
class UsersDirectoryAdapter implements UserDirectoryPort {

    private final UsersApi usersApi;

    @Override
    public Map<UUID, PlayerProfile> profiles(Collection<UUID> userIds) {
        return usersApi.findByIds(userIds).stream()
                .collect(Collectors.toMap(UserRef::id, UsersDirectoryAdapter::toProfile, (first, second) -> first));
    }

    @Override
    public Set<UUID> demoPlayerIds() {
        return usersApi.demoPlayerIds();
    }

    private static PlayerProfile toProfile(UserRef user) {
        return new PlayerProfile(user.id(), user.login(), user.avatar());
    }
}
