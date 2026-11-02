package com.fiply.friends.internal.adapter;

import com.fiply.friends.internal.port.UserDirectoryPort;
import com.fiply.users.UserRef;
import com.fiply.users.UsersApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Component("friendsUsersDirectoryAdapter")
@RequiredArgsConstructor
class UsersDirectoryAdapter implements UserDirectoryPort {

    private final UsersApi usersApi;

    @Override
    public Map<UUID, PlayerProfile> profiles(Collection<UUID> userIds) {
        return usersApi.findByIds(userIds).stream()
                .collect(Collectors.toMap(UserRef::id, UsersDirectoryAdapter::toProfile, (first, second) -> first));
    }

    @Override
    public boolean isActive(UUID userId) {
        return usersApi.isActive(userId);
    }

    @Override
    public Optional<UUID> findPlayerByLogin(String login) {
        return usersApi.findPlayerByLogin(login);
    }

    @Override
    public boolean hasChosenNickname(UUID userId) {
        return usersApi.hasChosenNickname(userId);
    }

    private static PlayerProfile toProfile(UserRef user) {
        return new PlayerProfile(user.id(), user.login(), user.avatar());
    }
}
