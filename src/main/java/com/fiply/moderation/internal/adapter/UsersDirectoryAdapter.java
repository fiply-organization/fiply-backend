package com.fiply.moderation.internal.adapter;

import com.fiply.moderation.internal.port.UserDirectoryPort;
import com.fiply.users.UserRef;
import com.fiply.users.UsersApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Component("moderationUsersDirectoryAdapter")
@RequiredArgsConstructor
class UsersDirectoryAdapter implements UserDirectoryPort {

    private final UsersApi usersApi;

    @Override
    public Map<UUID, String> logins(Collection<UUID> userIds) {
        return usersApi.findByIds(userIds).stream()
                .collect(Collectors.toMap(UserRef::id, UserRef::login, (first, second) -> first));
    }

    @Override
    public boolean isActive(UUID userId) {
        return usersApi.isActive(userId);
    }
}
