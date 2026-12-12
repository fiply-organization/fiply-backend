package com.fiply.audit.internal.adapter;

import com.fiply.audit.internal.port.UserDirectoryPort;
import com.fiply.users.UserRef;
import com.fiply.users.UsersApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Component("auditUsersDirectoryAdapter")
@RequiredArgsConstructor
class UsersDirectoryAdapter implements UserDirectoryPort {

    private final UsersApi usersApi;

    @Override
    public Map<UUID, String> logins(Collection<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return usersApi.findByIds(userIds).stream()
                .collect(Collectors.toMap(UserRef::id, UserRef::login, (first, second) -> first));
    }
}
