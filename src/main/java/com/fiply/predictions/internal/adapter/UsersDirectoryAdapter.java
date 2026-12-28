package com.fiply.predictions.internal.adapter;

import com.fiply.predictions.internal.port.UserDirectoryPort;
import com.fiply.users.UserRef;
import com.fiply.users.UsersApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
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

    @Override
    public Set<UUID> demoPlayerIds() {
        return usersApi.demoPlayerIds();
    }

    @Override
    public Set<UUID> accountsCreatedBetween(OffsetDateTime from, OffsetDateTime until) {
        return usersApi.findAccountsCreatedBetween(from, until);
    }

    private static PlayerProfile toProfile(UserRef user) {
        return new PlayerProfile(user.id(), user.login(), user.avatar());
    }
}
