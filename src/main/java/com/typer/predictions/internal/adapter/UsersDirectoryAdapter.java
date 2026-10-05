package com.typer.predictions.internal.adapter;

import com.typer.predictions.internal.port.UserDirectoryPort;
import com.typer.users.UserRef;
import com.typer.users.UsersApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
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
    public boolean hasChosenNickname(UUID userId) {
        return usersApi.hasChosenNickname(userId);
    }

    private static PlayerProfile toProfile(UserRef user) {
        return new PlayerProfile(user.id(), user.login(), user.avatarUrl());
    }
}
